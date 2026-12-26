package edu.hebeu.campus.module.auth.sso;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.SsoProperties;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 标准 Apereo CAS 协议实现（2.0/3.0）：
 * 授权地址 {casBaseUrl}{casLoginPath}?service={callbackUrl?state=...}，
 * 票据校验地址 {casBaseUrl}{casValidatePath}?service=...&ticket=ST-...，解析 CAS XML 响应中的 user 与 attributes。
 * <p>
 * 注意：学校统一身份认证实际部署参数（登录/校验路径、属性字段名）需在校园网/VPN 环境下抓包核实后通过配置覆盖。
 */
public class CasSsoClient implements SsoClient {

    private final SsoProperties properties;
    private final HttpClient httpClient;

    public CasSsoClient(SsoProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public SsoUser validateTicket(String ticket, String serviceUrl) {
        if (ticket == null || ticket.isBlank()) {
            throw new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证票据为空");
        }
        String validateUrl = properties.casBaseUrlOrDefault() + properties.casValidatePathOrDefault()
                + "?service=" + URLEncoder.encode(serviceUrl, StandardCharsets.UTF_8)
                + "&ticket=" + URLEncoder.encode(ticket.trim(), StandardCharsets.UTF_8);
        String body;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(validateUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/xml, text/xml, */*")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证服务暂不可用（HTTP " + response.statusCode() + "）");
            }
            body = response.body();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证服务暂不可用，请稍后重试");
        }
        return parseValidationResponse(body);
    }

    /**
     * 解析 CAS serviceValidate XML：提取 cas:user（学号）与 cas:attributes 中的姓名/学院/专业。
     * 校验失败（authenticationFailure）或无 user 时抛出 SSO_ERROR。
     */
    static SsoUser parseValidationResponse(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证票据校验失败");
        }
        Document document = Jsoup.parse(xml, "", Parser.xmlParser());
        Element success = findFirst(document, "authenticationsuccess");
        if (success == null) {
            Element failure = findFirst(document, "authenticationfailure");
            String code = failure == null ? "" : failure.attr("code");
            throw new BusinessException(ErrorCode.SSO_ERROR,
                    "统一身份认证票据无效或已过期" + (code.isBlank() ? "" : "（" + code + "）"));
        }
        String studentNo = "";
        Map<String, String> attributes = new HashMap<>();
        for (Element element : success.getAllElements()) {
            String name = localName(element);
            if ("user".equals(name) && studentNo.isEmpty()) {
                studentNo = element.text().trim();
            } else if ("attributes".equals(name)) {
                for (Element attr : element.children()) {
                    String value = attr.text().trim();
                    if (!value.isEmpty()) {
                        attributes.putIfAbsent(localName(attr), value);
                    }
                }
            }
        }
        if (studentNo.isEmpty()) {
            studentNo = firstAttribute(attributes, "xh", "studentno", "uid", "loginname");
        }
        if (studentNo.isEmpty()) {
            throw new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证未返回学号");
        }
        String realName = firstAttribute(attributes, "cn", "name", "xm", "realname", "displayname", "username");
        String college = firstAttribute(attributes, "college", "xy", "xymc", "department", "unit", "school");
        String major = firstAttribute(attributes, "major", "zy", "zymc", "speciality", "professional");
        return new SsoUser(studentNo, blankToNull(realName), blankToNull(college), blankToNull(major));
    }

    /** 不依赖命名空间前缀（cas:xxx / 无前缀）查找第一个本地名匹配的元素 */
    private static Element findFirst(Document document, String localNameLower) {
        for (Element element : document.getAllElements()) {
            if (localNameLower.equals(localName(element))) {
                return element;
            }
        }
        return null;
    }

    private static String localName(Element element) {
        String tag = element.tagName();
        int colon = tag.lastIndexOf(':');
        return (colon >= 0 ? tag.substring(colon + 1) : tag).toLowerCase();
    }

    private static String firstAttribute(Map<String, String> attributes, String... keys) {
        for (String key : keys) {
            String value = attributes.get(key.toLowerCase());
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 供测试/诊断使用的校验地址构造 */
    static List<String> validatePathCandidates(SsoProperties properties) {
        return List.of(properties.casValidatePathOrDefault());
    }
}
