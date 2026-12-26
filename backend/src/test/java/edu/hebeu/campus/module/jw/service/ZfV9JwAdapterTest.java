package edu.hebeu.campus.module.jw.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.JwProperties;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.entity.JwSession;
import edu.hebeu.campus.module.jw.mapper.JwSessionMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 使用本地伪正方 V9 HTTP 服务验证 ZfV9JwAdapter 的完整链路：
 * 获取 csrftoken / 公钥 → RSA 加密密码登录 → 保存加密会话 → 课表/考试/成绩查询 → 未绑定/密码错误/会话过期降级。
 */
class ZfV9JwAdapterTest {

    private static final long USER_ID = 7L;
    private static final String ACCOUNT = "230210999";
    private static final String PASSWORD = "secret-pass";

    private static HttpServer server;
    private static int port;
    private static KeyPair keyPair;
    private static final AtomicReference<String> decryptedPassword = new AtomicReference<>();
    private static final AtomicReference<String> lastTimetableForm = new AtomicReference<>();

    private final Map<Long, JwSession> rows = new ConcurrentHashMap<>();
    private final JwSessionMapper sessionMapper = mock(JwSessionMapper.class);
    private ZfV9JwAdapter adapter;

    @BeforeAll
    static void startFakeZf() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        keyPair = generator.generateKeyPair();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/xtgl/login_slogin.html", ZfV9JwAdapterTest::handleLogin);
        server.createContext("/xtgl/login_getPublicKey.html", ZfV9JwAdapterTest::handlePublicKey);
        server.createContext("/xtgl/index_initMenu.html", ZfV9JwAdapterTest::handleIndex);
        server.createContext("/kbcx/xskbcx_cxXsgrkb.html", ZfV9JwAdapterTest::handleTimetable);
        server.createContext("/kwgl/kscx_cxXsksxxIndex.html", ZfV9JwAdapterTest::handleExams);
        server.createContext("/cjcx/cjcx_cxXsgrcj.html", ZfV9JwAdapterTest::handleGrades);
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterAll
    static void stopFakeZf() {
        if (server != null) {
            server.stop(0);
        }
    }

    @BeforeEach
    void setUp() {
        rows.clear();
        decryptedPassword.set(null);
        lastTimetableForm.set(null);
        when(sessionMapper.insert(any(JwSession.class))).thenAnswer(inv -> {
            JwSession session = inv.getArgument(0);
            session.setId(1L);
            rows.put(session.getUserId(), session);
            return 1;
        });
        when(sessionMapper.updateById(any(JwSession.class))).thenAnswer(inv -> {
            JwSession session = inv.getArgument(0);
            rows.put(session.getUserId(), session);
            return 1;
        });
        when(sessionMapper.selectOne(any())).thenAnswer(inv -> rows.get(USER_ID));
        when(sessionMapper.delete(any())).thenAnswer(inv -> {
            rows.remove(USER_ID);
            return 1;
        });
        adapter = newAdapter("http://127.0.0.1:" + port, Duration.ofSeconds(3));
    }

    private ZfV9JwAdapter newAdapter(String baseUrl, Duration timeout) {
        JwProperties properties = new JwProperties(baseUrl, "unit-test-session-key-0123456789",
                Duration.ofMinutes(30), timeout, "0 0 7 * * *");
        return new ZfV9JwAdapter(properties, sessionMapper, new ObjectMapper());
    }

    // ---------- 伪正方 V9 服务端 ----------

    private static void respond(HttpExchange exchange, int status, String body, String... setCookies) throws IOException {
        for (String cookie : setCookies) {
            exchange.getResponseHeaders().add("Set-Cookie", cookie);
        }
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
        if (status == 302) {
            exchange.getResponseHeaders().add("Location", "/xtgl/index_initMenu.html?jsdm=xs");
            exchange.sendResponseHeaders(302, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
        }
        exchange.close();
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> form = new ConcurrentHashMap<>();
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                form.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return form;
    }

    private static void handleLogin(HttpExchange exchange) throws IOException {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            respond(exchange, 200,
                    "<html><form><input name=\"csrftoken\" value=\"csrf-123,abc\"/><input name=\"mm\"/></form></html>",
                    "JSESSIONID=sess1; Path=/", "route=node1; Path=/");
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> form = parseForm(body);
        boolean ok = "csrf-123,abc".equals(form.get("csrftoken")) && ACCOUNT.equals(form.get("yhm"))
                && cookie != null && cookie.contains("JSESSIONID=sess1");
        if (ok) {
            try {
                Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
                cipher.init(Cipher.DECRYPT_MODE, keyPair.getPrivate());
                String plain = new String(cipher.doFinal(Base64.getDecoder().decode(form.get("mm"))), StandardCharsets.UTF_8);
                decryptedPassword.set(plain);
                if (PASSWORD.equals(plain)) {
                    respond(exchange, 302, null, "JSESSIONID=sess2; Path=/");
                    return;
                }
                if ("need-captcha".equals(plain)) {
                    respond(exchange, 200, "<html><p id=\"tips\" class=\"bg_danger\">请输入验证码后重试</p>"
                            + "<input type=\"text\" name=\"yzm\"/></html>");
                    return;
                }
            } catch (Exception ignored) {
                // 解密失败按登录失败处理
            }
        }
        respond(exchange, 200, "<html><form><input name=\"mm\"/></form><div class=\"tips\">用户名或密码错误</div></html>");
    }

    private static void handlePublicKey(HttpExchange exchange) throws IOException {
        String modulus = Base64.getEncoder().encodeToString(((java.security.interfaces.RSAPublicKey) keyPair.getPublic()).getModulus().toByteArray());
        String exponent = Base64.getEncoder().encodeToString(((java.security.interfaces.RSAPublicKey) keyPair.getPublic()).getPublicExponent().toByteArray());
        byte[] bytes = ("{\"modulus\":\"" + modulus + "\",\"exponent\":\"" + exponent + "\"}").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static boolean loggedIn(HttpExchange exchange) {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        return cookie != null && cookie.contains("JSESSIONID=sess2");
    }

    private static void handleIndex(HttpExchange exchange) throws IOException {
        if (!loggedIn(exchange)) {
            exchange.getResponseHeaders().add("Location", "/xtgl/login_slogin.html");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
            return;
        }
        respond(exchange, 200, "<html><script>clickMenu('N253508','/kbcx/xskbcx_cxXskbcxIndex.html','个人课表查询','null')</script></html>");
    }

    private static void handleTimetable(HttpExchange exchange) throws IOException {
        if (!loggedIn(exchange)) {
            respond(exchange, 302, null);
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        lastTimetableForm.set(body);
        String json = """
                {"kbList": [
                  {"kcmc": "数据结构", "xm": "王老师", "cdmc": "J01西106", "day": "1", "jcs": "1-2",
                   "zcd": "1-16周", "xf": "4.0", "khfsmc": "考试", "kcxszc": "4", "jxb_id": "J001", "kch_id": "C001"}
                ]}
                """;
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void handleExams(HttpExchange exchange) throws IOException {
        if (!loggedIn(exchange)) {
            respond(exchange, 302, null);
            return;
        }
        String json = """
                {"items": [
                  {"kcmc": "数据结构", "ksmc": "2026-2027-1 期末考试", "kssj": "2027-01-10 09:00-11:00",
                   "cdmc": "J01西106", "cdjc": "第2场", "kch": "C001"},
                  {"kcmc": "高等数学", "ksmc": "2026-2027-1 补考", "kssj": "2027-02-20 14:30-16:30",
                   "cdmc": "J01西101", "kch": "C003"}
                ]}
                """;
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void handleGrades(HttpExchange exchange) throws IOException {
        if (!loggedIn(exchange)) {
            respond(exchange, 302, null);
            return;
        }
        String json = """
                {"items": [
                  {"kcmc": "数据结构", "xf": "4.0", "cj": "92", "jd": "4.2", "kcxzmc": "专业必修", "kch": "C001"}
                ]}
                """;
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    // ---------- 测试用例 ----------

    @Test
    void encryptPasswordProducesRsaCiphertextDecryptableByPrivateKey() throws Exception {
        String modulus = Base64.getEncoder().encodeToString(((java.security.interfaces.RSAPublicKey) keyPair.getPublic()).getModulus().toByteArray());
        String exponent = Base64.getEncoder().encodeToString(((java.security.interfaces.RSAPublicKey) keyPair.getPublic()).getPublicExponent().toByteArray());

        String encrypted = ZfV9JwAdapter.encryptPassword(modulus, exponent, PASSWORD);

        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.DECRYPT_MODE, keyPair.getPrivate());
        String decrypted = new String(cipher.doFinal(Base64.getDecoder().decode(encrypted)), StandardCharsets.UTF_8);
        assertEquals(PASSWORD, decrypted);
        assertEquals(BigInteger.valueOf(65537), ((java.security.interfaces.RSAPublicKey) keyPair.getPublic()).getPublicExponent());
    }

    @Test
    void bindFetchesTimetableExamsGradesAndStoresEncryptedSession() {
        assertFalse(adapter.isBound(USER_ID));

        adapter.bind(USER_ID, ACCOUNT, PASSWORD);

        assertEquals(PASSWORD, decryptedPassword.get());
        assertTrue(adapter.isBound(USER_ID));
        JwSession saved = rows.get(USER_ID);
        assertNotNull(saved);
        assertEquals("zf-v9", saved.getAdapter());
        assertEquals(0, saved.getAutoSync());
        assertTrue(saved.getExpireAt().isAfter(LocalDateTime.now()));
        assertFalse(saved.getSessionData().contains("sess2"), "会话 Cookie 必须以密文存储");
        assertFalse(saved.getSessionData().contains("JSESSIONID"));

        List<JwCourse> courses = adapter.fetchTimetable(USER_ID, 2026, 3);
        assertEquals(1, courses.size());
        assertEquals("数据结构", courses.get(0).name());
        assertTrue(lastTimetableForm.get().contains("xnm=2026"));
        assertTrue(lastTimetableForm.get().contains("xqm=3"));

        List<JwExam> exams = adapter.fetchExams(USER_ID, 2026, 3);
        assertEquals(2, exams.size());
        assertEquals("数据结构 期末考试", exams.get(0).title());
        assertEquals("MAKEUP", exams.get(1).eventType());

        List<JwGrade> grades = adapter.fetchGrades(USER_ID, 2026, 3);
        assertEquals(1, grades.size());
        assertEquals("92", grades.get(0).score());
        assertEquals("2026-2027 第一学期", grades.get(0).termName());

        adapter.unbind(USER_ID);
        assertFalse(adapter.isBound(USER_ID));
        assertTrue(rows.isEmpty());
    }

    @Test
    void bindWithWrongPasswordRejectedAndNoSessionSaved() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> adapter.bind(USER_ID, ACCOUNT, "wrong-password"));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("教务账号或密码错误"));
        assertTrue(rows.isEmpty());
        assertFalse(adapter.isBound(USER_ID));
    }

    @Test
    void bindWithCaptchaRequiredThrowsClearMessage() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> adapter.bind(USER_ID, ACCOUNT, "need-captcha"));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("验证码"));
        assertTrue(rows.isEmpty());
    }

    @Test
    void extractLoginTipsParsesRealZfFailurePage() {
        String html = "<html><p id=\"tips\" class=\"bg_danger sl_danger\">"
                + "<span class=\"glyphicon\"></span>用户名或密码不正确，请重新输入！</p></html>";
        String tips = ZfV9JwAdapter.extractLoginTips(html);
        assertEquals("用户名或密码不正确，请重新输入！", tips);
        assertFalse(ZfV9JwAdapter.captchaRequired(html, tips));
        assertTrue(ZfV9JwAdapter.captchaRequired("<input name=\"dlsfbxyzm\" value=\"1\">", ""));
        assertFalse(ZfV9JwAdapter.captchaRequired("<input name=\"dlsfbxyzm\" value=\"0\">", ""));
    }

    @Test
    void fetchWithoutBindingThrowsJwUnavailable() {
        BusinessException ex = assertThrows(BusinessException.class, () -> adapter.fetchExams(USER_ID));

        assertEquals(ErrorCode.JW_UNAVAILABLE, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("尚未绑定"));
    }

    @Test
    void fetchWithExpiredSessionThrowsJwUnavailable() {
        JwSession expired = new JwSession();
        expired.setUserId(USER_ID);
        expired.setAdapter("zf-v9");
        expired.setSessionData("irrelevant");
        expired.setExpireAt(LocalDateTime.now().minusMinutes(1));
        rows.put(USER_ID, expired);

        BusinessException ex = assertThrows(BusinessException.class, () -> adapter.fetchTimetable(USER_ID));

        assertEquals(ErrorCode.JW_UNAVAILABLE, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("过期") || ex.getMessage().contains("尚未绑定"));
    }

    @Test
    void serverUnavailableDegradesToJwUnavailable() {
        ZfV9JwAdapter downAdapter = newAdapter("http://127.0.0.1:1", Duration.ofMillis(500));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> downAdapter.bind(USER_ID, ACCOUNT, PASSWORD));

        assertEquals(ErrorCode.JW_UNAVAILABLE, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("暂不可用"));
    }
}
