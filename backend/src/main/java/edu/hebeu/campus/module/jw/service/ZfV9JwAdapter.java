package edu.hebeu.campus.module.jw.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.JwProperties;
import edu.hebeu.campus.infra.AesGcmCrypto;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;
import edu.hebeu.campus.module.jw.entity.JwSession;
import edu.hebeu.campus.module.jw.mapper.JwSessionMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 正方 V9 教务真实适配器（备选方案 B：用户在"教务查询"页主动绑定本人教务账号密码一次，
 * 密码仅用于本次登录换取会话 Cookie，不落库；会话 Cookie 经 AES-GCM 加密后存入 jw_session）。
 * <p>
 * 流程与接口依据 docs/教务接口备忘.md；若正方侧后续与统一身份认证打通，可在此适配器中复用 SSO 会话（方案 A）。
 */
@Component
public class ZfV9JwAdapter implements JwAdapter {

    private static final Logger log = LoggerFactory.getLogger(ZfV9JwAdapter.class);

    public static final String CODE = "zf-v9";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36 CampusWebsite/0.1";

    private final JwProperties properties;
    private final JwSessionMapper sessionMapper;
    private final ObjectMapper objectMapper;
    private final AesGcmCrypto crypto;
    private final HttpClient httpClient;

    public ZfV9JwAdapter(JwProperties properties, JwSessionMapper sessionMapper, ObjectMapper objectMapper) {
        this.properties = properties;
        this.sessionMapper = sessionMapper;
        this.objectMapper = objectMapper;
        this.crypto = new AesGcmCrypto(properties.sessionKeyOrDefault());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeoutOrDefault())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public boolean isBound(Long userId) {
        JwSession session = findSession(userId);
        return session != null && session.getExpireAt() != null
                && session.getExpireAt().isAfter(LocalDateTime.now())
                && session.getSessionData() != null && !session.getSessionData().isBlank();
    }

    // ---------- 登录绑定 ----------

    @Override
    public void bind(Long userId, String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "教务账号和密码不能为空");
        }
        String base = baseUrl();
        Map<String, String> cookies = new LinkedHashMap<>();
        try {
            HttpResult loginPage = get(base + "/xtgl/login_slogin.html", cookies, null);
            if (loginPage.status >= 400) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用（HTTP " + loginPage.status + "）");
            }
            Document doc = Jsoup.parse(loginPage.body);
            String csrf = doc.select("input[name=csrftoken]").attr("value");
            if (csrf == null || csrf.isBlank()) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务登录页结构异常：未找到 csrftoken");
            }

            HttpResult keyResult = get(base + "/xtgl/login_getPublicKey.html?time=" + System.currentTimeMillis(), cookies,
                    base + "/xtgl/login_slogin.html");
            JsonNode keyJson = objectMapper.readTree(keyResult.body);
            String modulus = keyJson.path("modulus").asText("");
            String exponent = keyJson.path("exponent").asText("");
            if (modulus.isBlank() || exponent.isBlank()) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "获取教务登录公钥失败");
            }
            String encryptedPassword = encryptPassword(modulus, exponent, password);

            String form = "csrftoken=" + urlEncode(csrf)
                    + "&language=zh_CN"
                    + "&yhm=" + urlEncode(username.trim())
                    + "&mm=" + urlEncode(encryptedPassword);
            HttpResult loginResult = postForm(base + "/xtgl/login_slogin.html?time=" + System.currentTimeMillis(), form, cookies,
                    base + "/xtgl/login_slogin.html");
            if (loginResult.status >= 400) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用（HTTP " + loginResult.status + "）");
            }
            // 登录失败时正方返回 200 + 登录页，页面 #tips/.tips 中带有明确原因（如“用户名或密码不正确”）
            String loginTips = extractLoginTips(loginResult.body);
            if (captchaRequired(loginResult.body, loginTips)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "教务系统要求输入验证码（多次登录失败后触发），请先前往教务系统网页完成一次登录或稍后再试");
            }
            if (!loginTips.isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "教务账号或密码错误（教务系统提示：" + loginTips + "）");
            }

            HttpResult index = get(base + "/xtgl/index_initMenu.html?jsdm=xs", cookies, base + "/xtgl/login_slogin.html");
            if (index.status >= 300 || index.body.contains("name=\"mm\"") || index.body.contains("name='mm'")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "教务账号或密码错误，请确认后重试");
            }
            if (!index.body.contains("clickMenu") && !index.body.contains("xs")) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务登录结果无法识别，请稍后重试");
            }
            saveSession(userId, username.trim(), cookies);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用，请稍后重试");
        }
    }

    @Override
    public void unbind(Long userId) {
        sessionMapper.delete(Wrappers.<JwSession>lambdaQuery()
                .eq(JwSession::getUserId, userId)
                .eq(JwSession::getAdapter, CODE));
    }

    // ---------- 数据查询 ----------

    @Override
    public List<JwExam> fetchExams(Long userId) {
        return fetchExams(userId, null, null);
    }

    @Override
    public List<JwCourse> fetchTimetable(Long userId) {
        return fetchTimetable(userId, null, null);
    }

    @Override
    public List<JwGrade> fetchGrades(Long userId) {
        return fetchGrades(userId, null, null);
    }

    @Override
    public List<JwExam> fetchExams(Long userId, Integer xnm, Integer xqm) {
        int[] term = resolveTerm(xnm, xqm);
        return withSession(userId, session -> {
            String form = "xnm=" + term[0] + "&xqm=" + term[1]
                    + "&queryModel.showCount=100&queryModel.currentPage=1"
                    + "&queryModel.sortName=&queryModel.sortOrder=asc&time=1";
            String body = postData(session, "/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105", form,
                    "/xtgl/index_initMenu.html?jsdm=xs");
            return ZfV9Parser.parseExams(objectMapper.readTree(body));
        });
    }

    @Override
    public List<JwCourse> fetchTimetable(Long userId, Integer xnm, Integer xqm) {
        int[] term = resolveTerm(xnm, xqm);
        return withSession(userId, session -> {
            String form = "xnm=" + term[0] + "&xqm=" + term[1];
            String body = postData(session, "/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N253508", form,
                    "/xtgl/index_initMenu.html?jsdm=xs");
            return ZfV9Parser.parseTimetable(objectMapper.readTree(body));
        });
    }

    @Override
    public List<JwGrade> fetchGrades(Long userId, Integer xnm, Integer xqm) {
        return fetchGrades(userId, xnm, xqm, null, null);
    }

    @Override
    public List<JwGrade> fetchGrades(Long userId, Integer xnm, Integer xqm, String sortName, String sortOrder) {
        int[] term = resolveTerm(xnm, xqm);
        String safeSortName = sortName == null ? "" : sortName.replaceAll("[^a-zA-Z0-9_]", "");
        String safeSortOrder = "desc".equalsIgnoreCase(sortOrder) ? "desc" : "asc";
        return withSession(userId, session -> {
            // 真实正方成绩查询接口支持 queryModel.sortName=cj 按成绩升/降序排序（已实测）
            String form = "xnm=" + term[0] + "&xqm=" + term[1]
                    + "&queryModel.showCount=100&queryModel.currentPage=1"
                    + "&queryModel.sortName=" + safeSortName + "&queryModel.sortOrder=" + safeSortOrder + "&time=0";
            String body = postData(session, "/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005", form,
                    "/xtgl/index_initMenu.html?jsdm=xs");
            String trimmed = body.trim();
            if (!trimmed.startsWith("{")) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务成绩接口返回异常，请稍后重试");
            }
            return ZfV9Parser.parseGrades(objectMapper.readTree(trimmed), term[0], term[1]);
        });
    }

    @Override
    public JwStudentProfile fetchProfile(Long userId) {
        return withSession(userId, session -> {
            String base = baseUrl();
            HttpResult result = get(base + "/xsxxxggl/xsgrxxwh_cxXsgrxx.html?gnmkdm=N100808", session.cookies(),
                    base + "/xtgl/index_initMenu.html?jsdm=xs");
            if (isExpired(result)) {
                throw new SessionExpiredException();
            }
            if (result.status >= 400) {
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统返回异常（HTTP " + result.status + "）");
            }
            JwStudentProfile profile = ZfV9Parser.parseStudentProfile(result.body);
            if (profile.name() == null && profile.studentNo() == null) {
                String title = Jsoup.parse(result.body).title();
                log.warn("教务学籍信息解析为空 status={} length={} title={} location={} hasStuInfo={}",
                        result.status, result.body.length(), title, result.location,
                        result.body.contains("xsgrxxwh"));
                throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "未解析到教务学籍信息，请稍后重试");
            }
            return profile;
        });
    }

    // ---------- 会话管理 ----------

    private interface SessionCall<T> {
        T apply(StoredSession session) throws Exception;
    }

    private <T> T withSession(Long userId, SessionCall<T> call) {
        JwSession entity = findSession(userId);
        if (entity == null || entity.getExpireAt() == null || !entity.getExpireAt().isAfter(LocalDateTime.now())
                || entity.getSessionData() == null || entity.getSessionData().isBlank()) {
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "尚未绑定教务账号或会话已过期，请重新绑定");
        }
        StoredSession stored;
        try {
            stored = objectMapper.readValue(crypto.decrypt(entity.getSessionData()), StoredSession.class);
            if (stored.cookies() == null) {
                stored = new StoredSession(stored.username(), new LinkedHashMap<>());
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务会话数据损坏，请重新绑定教务账号");
        }
        Map<String, String> cookies = new LinkedHashMap<>(stored.cookies());
        try {
            T result = call.apply(new StoredSession(stored.username(), cookies));
            entity.setSessionData(crypto.encrypt(objectMapper.writeValueAsString(
                    new StoredSession(stored.username(), cookies))));
            entity.setExpireAt(LocalDateTime.now().plus(properties.sessionTtlOrDefault()));
            sessionMapper.updateById(entity);
            return result;
        } catch (SessionExpiredException ex) {
            entity.setExpireAt(LocalDateTime.now());
            sessionMapper.updateById(entity);
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务会话已过期，请重新绑定教务账号");
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用，请稍后重试");
        }
    }

    /**
     * 提取正方登录失败页的提示文本（如“用户名或密码不正确，请重新输入！”）；成功跳转页或空响应返回空串。
     */
    static String extractLoginTips(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        Document doc = Jsoup.parse(body);
        String tips = doc.select("#tips, .tips").text();
        return tips.replaceAll("\\s+", " ").trim();
    }

    /**
     * 判断正方登录是否要求图形验证码：页面出现验证码输入框、dlsfbxyzm=1，或提示文本包含“验证码”。
     */
    static boolean captchaRequired(String body, String tips) {
        if (tips != null && tips.contains("验证码")) {
            return true;
        }
        if (body == null || body.isBlank()) {
            return false;
        }
        Document doc = Jsoup.parse(body);
        if ("1".equals(doc.select("input[name=dlsfbxyzm]").attr("value"))) {
            return true;
        }
        return !doc.select("input[name=yzm]").isEmpty();
    }

    private String postData(StoredSession session, String path, String form, String refererPath) throws Exception {
        String base = baseUrl();
        HttpResult result = postForm(base + path, form, session.cookies(), base + refererPath);
        if (isExpired(result)) {
            throw new SessionExpiredException();
        }
        if (result.status >= 400) {
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统返回异常（HTTP " + result.status + "）");
        }
        return result.body;
    }

    private boolean isExpired(HttpResult result) {
        if (result.status >= 300 && result.status < 400 && result.location != null
                && result.location.contains("login_slogin")) {
            return true;
        }
        return result.body != null && (result.body.contains("login_slogin.html") && result.body.contains("name=\"mm\""));
    }

    private void saveSession(Long userId, String username, Map<String, String> cookies) {
        String encrypted = crypto.encrypt(toJson(new StoredSession(username, cookies)));
        LocalDateTime expireAt = LocalDateTime.now().plus(properties.sessionTtlOrDefault());
        JwSession existing = findSession(userId);
        if (existing == null) {
            JwSession session = new JwSession();
            session.setUserId(userId);
            session.setAdapter(CODE);
            session.setSessionData(encrypted);
            session.setExpireAt(expireAt);
            session.setAutoSync(0);
            sessionMapper.insert(session);
        } else {
            existing.setSessionData(encrypted);
            existing.setExpireAt(expireAt);
            sessionMapper.updateById(existing);
        }
    }

    private JwSession findSession(Long userId) {
        return sessionMapper.selectOne(Wrappers.<JwSession>lambdaQuery()
                .eq(JwSession::getUserId, userId)
                .eq(JwSession::getAdapter, CODE));
    }

    private String toJson(StoredSession session) {
        try {
            return objectMapper.writeValueAsString(session);
        } catch (Exception ex) {
            throw new IllegalStateException("序列化教务会话失败", ex);
        }
    }

    // ---------- HTTP 辅助 ----------

    private HttpResult get(String url, Map<String, String> cookies, String referer) throws Exception {
        return send(buildRequest(url, cookies, referer).GET().build(), cookies);
    }

    private HttpResult postForm(String url, String form, Map<String, String> cookies, String referer) throws Exception {
        return send(buildRequest(url, cookies, referer)
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build(), cookies);
    }

    private HttpRequest.Builder buildRequest(String url, Map<String, String> cookies, String referer) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(properties.requestTimeoutOrDefault())
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/javascript, text/html, */*; q=0.01");
        if (referer != null) {
            builder.header("Referer", referer);
        }
        if (cookies != null && !cookies.isEmpty()) {
            StringBuilder cookieHeader = new StringBuilder();
            cookies.forEach((k, v) -> {
                if (cookieHeader.length() > 0) {
                    cookieHeader.append("; ");
                }
                cookieHeader.append(k).append('=').append(v);
            });
            builder.header("Cookie", cookieHeader.toString());
        }
        return builder;
    }

    private HttpResult send(HttpRequest request, Map<String, String> cookies) throws Exception {
        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (cookies != null) {
            for (String setCookie : response.headers().allValues("Set-Cookie")) {
                int semicolon = setCookie.indexOf(';');
                String pair = semicolon >= 0 ? setCookie.substring(0, semicolon) : setCookie;
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    cookies.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
                }
            }
        }
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        Charset charset = StandardCharsets.UTF_8;
        if (contentType.toLowerCase().contains("gbk") || contentType.toLowerCase().contains("gb2312")) {
            charset = Charset.forName("GBK");
        }
        String body = new String(response.body(), charset);
        String location = response.headers().firstValue("Location").orElse(null);
        return new HttpResult(response.statusCode(), body, location);
    }

    private String baseUrl() {
        String base = properties.zfBaseUrl() == null || properties.zfBaseUrl().isBlank()
                ? "https://jwglxxfwpt.hebeu.edu.cn" : properties.zfBaseUrl().trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private int[] resolveTerm(Integer xnm, Integer xqm) {
        if (xnm != null && xqm != null) {
            return new int[]{xnm, xqm};
        }
        LocalDate now = LocalDate.now();
        int year = now.getYear();
        int month = now.getMonthValue();
        if (month >= 8) {
            return new int[]{year, 3};
        }
        if (month == 1) {
            return new int[]{year - 1, 3};
        }
        return new int[]{year - 1, 12};
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * 正方登录密码加密：modulus / exponent 为 Base64 编码的大端整数，使用 RSA PKCS#1 v1.5 加密后 Base64 输出。
     */
    static String encryptPassword(String modulusBase64, String exponentBase64, String password) throws Exception {
        BigInteger modulus = new BigInteger(1, Base64.getDecoder().decode(modulusBase64));
        BigInteger exponent = new BigInteger(1, Base64.getDecoder().decode(exponentBase64));
        PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        return Base64.getEncoder().encodeToString(cipher.doFinal(password.getBytes(StandardCharsets.UTF_8)));
    }

    private record StoredSession(String username, Map<String, String> cookies) {
    }

    private record HttpResult(int status, String body, String location) {
    }

    private static final class SessionExpiredException extends RuntimeException {
    }

    /** 仅供测试/诊断：当前会话 TTL */
    Duration sessionTtl() {
        return Objects.requireNonNullElse(properties.sessionTtlOrDefault(), Duration.ofDays(7));
    }
}
