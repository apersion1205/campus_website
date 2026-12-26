package edu.hebeu.campus.module.auth.sso;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.SsoProperties;
import edu.hebeu.campus.module.auth.service.LoginCodeStore;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 统一身份认证（CAS 协议）流程测试：state 存储、CasSsoClient 票据校验解析、SsoService 登录编排。
 */
class SsoFlowTest {

    private static HttpServer casServer;
    private static int casPort;
    private static final AtomicReference<String> lastQuery = new AtomicReference<>();
    private static volatile String responseXml = "";
    private static volatile int responseStatus = 200;

    @BeforeAll
    static void startFakeCas() throws Exception {
        casServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        casServer.createContext("/authserver/serviceValidate", exchange -> {
            lastQuery.set(exchange.getRequestURI().getRawQuery());
            respond(exchange, responseStatus, responseXml);
        });
        casServer.start();
        casPort = casServer.getAddress().getPort();
    }

    @AfterAll
    static void stopFakeCas() {
        if (casServer != null) {
            casServer.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/xml; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static final String SUCCESS_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <cas:serviceResponse xmlns:cas='http://www.yale.edu/tp/cas'>
              <cas:authenticationSuccess>
                <cas:user>230210999</cas:user>
                <cas:attributes>
                  <cas:cn>张三</cas:cn>
                  <cas:college>计算机科学与技术学院</cas:college>
                  <cas:major>计算机科学与技术</cas:major>
                  <cas:authenticationDate>2026-12-26T08:00:00+08:00</cas:authenticationDate>
                </cas:attributes>
              </cas:authenticationSuccess>
            </cas:serviceResponse>
            """;

    private static SsoProperties props(String mode, String casBaseUrl) {
        return new SsoProperties(mode, false, casBaseUrl, "/authserver/login", "/authserver/serviceValidate",
                null, "http://fe.test/login", "http://fe.test/auth/callback");
    }

    // ---------- CasSsoClient ----------

    @Test
    void casClientValidatesTicketAgainstFakeServerAndParsesAttributes() {
        responseStatus = 200;
        responseXml = SUCCESS_XML;
        CasSsoClient client = new CasSsoClient(props("cas", "http://127.0.0.1:" + casPort));

        SsoUser user = client.validateTicket("ST-100-abc", "https://campus.example.com/api/v1/auth/sso/callback?state=s1");

        assertEquals("230210999", user.studentNo());
        assertEquals("张三", user.realName());
        assertEquals("计算机科学与技术学院", user.college());
        assertEquals("计算机科学与技术", user.major());
        String query = lastQuery.get();
        assertNotNull(query);
        assertTrue(query.contains("ticket=ST-100-abc"));
        assertTrue(query.contains("service=https%3A%2F%2Fcampus.example.com%2Fapi%2Fv1%2Fauth%2Fsso%2Fcallback%3Fstate%3Ds1"));
    }

    @Test
    void casClientParsesFailureAndMissingUserAndHttpErrors() {
        responseStatus = 200;
        responseXml = "<cas:serviceResponse xmlns:cas='http://www.yale.edu/tp/cas'>"
                + "<cas:authenticationFailure code='INVALID_TICKET'>ticket ST-bad not recognized</cas:authenticationFailure>"
                + "</cas:serviceResponse>";
        CasSsoClient client = new CasSsoClient(props("cas", "http://127.0.0.1:" + casPort));

        BusinessException failure = assertThrows(BusinessException.class,
                () -> client.validateTicket("ST-bad", "http://cb"));
        assertEquals(ErrorCode.SSO_ERROR, failure.getErrorCode());
        assertTrue(failure.getMessage().contains("票据无效"));
        assertTrue(failure.getMessage().contains("INVALID_TICKET"));

        responseXml = "<cas:serviceResponse xmlns:cas='http://www.yale.edu/tp/cas'>"
                + "<cas:authenticationSuccess><cas:attributes><cas:cn>无学号</cas:cn></cas:attributes>"
                + "</cas:authenticationSuccess></cas:serviceResponse>";
        BusinessException noUser = assertThrows(BusinessException.class,
                () -> client.validateTicket("ST-1", "http://cb"));
        assertTrue(noUser.getMessage().contains("未返回学号"));

        // 学号可从 attributes 的 xh 回退读取，无前缀命名空间也可解析
        responseXml = "<serviceResponse><authenticationSuccess><attributes><xh>230210001</xh><name>李四</name>"
                + "</attributes></authenticationSuccess></serviceResponse>";
        SsoUser fallback = client.validateTicket("ST-2", "http://cb");
        assertEquals("230210001", fallback.studentNo());
        assertEquals("李四", fallback.realName());
        assertNull(fallback.college());

        responseStatus = 503;
        responseXml = "unavailable";
        BusinessException unavailable = assertThrows(BusinessException.class,
                () -> client.validateTicket("ST-3", "http://cb"));
        assertEquals(ErrorCode.SSO_ERROR, unavailable.getErrorCode());
        assertTrue(unavailable.getMessage().contains("暂不可用"));

        CasSsoClient downClient = new CasSsoClient(props("cas", "http://127.0.0.1:1"));
        BusinessException down = assertThrows(BusinessException.class,
                () -> downClient.validateTicket("ST-4", "http://cb"));
        assertEquals(ErrorCode.SSO_ERROR, down.getErrorCode());

        BusinessException blankTicket = assertThrows(BusinessException.class,
                () -> client.validateTicket("  ", "http://cb"));
        assertTrue(blankTicket.getMessage().contains("票据为空"));
    }

    // ---------- SsoStateStore ----------

    @Test
    @SuppressWarnings("unchecked")
    void ssoStateStoreCreatesAndConsumesOnce() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        SsoStateStore store = new SsoStateStore(redis);

        String state = store.create("/calendar?tab=week");
        assertEquals(32, state.length());
        verify(ops).set("auth:sso-state:" + state, "/calendar?tab=week", Duration.ofMinutes(5));

        when(ops.getAndDelete("auth:sso-state:" + state)).thenReturn("/calendar?tab=week", (String) null);
        assertEquals("/calendar?tab=week", store.consume(state));
        assertNull(store.consume(state));
        assertNull(store.consume(null));
        assertNull(store.consume("  "));

        String state2 = store.create(null);
        verify(ops).set("auth:sso-state:" + state2, "/", Duration.ofMinutes(5));
    }

    // ---------- SsoService ----------

    private static final class Fixture {
        final SsoClient client = mock(SsoClient.class);
        final SsoStateStore stateStore = mock(SsoStateStore.class);
        final UserAccountService accountService = mock(UserAccountService.class);
        final LoginCodeStore loginCodeStore = mock(LoginCodeStore.class);
        final SsoService service;

        Fixture(String mode) {
            this.service = new SsoService(client, stateStore, accountService, loginCodeStore, props(mode, "https://cas.test"));
        }
    }

    @Test
    void startLoginBuildsCasAuthorizeUrlWithStateAndSanitizedRedirect() {
        Fixture f = new Fixture("cas");
        when(f.stateStore.create("/calendar?tab=week")).thenReturn("state123");

        String url = f.service.startLogin("/calendar?tab=week", "https://campus.example.com/api/v1/auth/sso/callback");

        assertEquals("https://cas.test/authserver/login?service="
                + "https%3A%2F%2Fcampus.example.com%2Fapi%2Fv1%2Fauth%2Fsso%2Fcallback%3Fstate%3Dstate123", url);

        f.service.startLogin("//evil.com/x", "https://cb");
        f.service.startLogin("https://evil.com", "https://cb");
        f.service.startLogin("/ok\r\nSet-Cookie: a=b", "https://cb");
        verify(f.stateStore, org.mockito.Mockito.times(3)).create("/");
    }

    @Test
    void startLoginRejectedInMockMode() {
        Fixture f = new Fixture("mock");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> f.service.startLogin("/", "https://cb"));
        assertEquals(ErrorCode.SSO_ERROR, ex.getErrorCode());
    }

    @Test
    void callbackSuccessCreatesAccountAndRedirectsWithOneTimeCode() {
        Fixture f = new Fixture("cas");
        when(f.stateStore.consume("s1")).thenReturn("/jw");
        when(f.client.validateTicket("ST-1", "https://api.test/api/v1/auth/sso/callback?state=s1"))
                .thenReturn(new SsoUser("230210999", "张三", "计算机学院", "计科"));
        SysUser user = new SysUser();
        user.setId(9L);
        when(f.accountService.findOrCreateFromSso("230210999", "张三", "计算机学院", "计科")).thenReturn(user);
        when(f.loginCodeStore.create(9L)).thenReturn("code-abc");

        String redirect = f.service.handleCallback("s1", "ST-1", "https://api.test/api/v1/auth/sso/callback");

        assertEquals("http://fe.test/auth/callback?code=code-abc&redirect=%2Fjw", redirect);
        verify(f.client).validateTicket("ST-1", "https://api.test/api/v1/auth/sso/callback?state=s1");
    }

    @Test
    void callbackErrorsRedirectToFrontendLoginWithMessage() {
        Fixture f = new Fixture("cas");
        // state 缺失
        String missingState = f.service.handleCallback(null, "ST-1", "https://cb");
        assertTrue(missingState.startsWith("http://fe.test/login?ssoError="));
        assertTrue(java.net.URLDecoder.decode(missingState, StandardCharsets.UTF_8).contains("state 参数缺失"));
        verify(f.client, never()).validateTicket(anyString(), anyString());

        // state 无效/过期（一次性消费）
        when(f.stateStore.consume("bad")).thenReturn(null);
        String invalidState = f.service.handleCallback("bad", "ST-1", "https://cb");
        assertTrue(java.net.URLDecoder.decode(invalidState, StandardCharsets.UTF_8).contains("state 参数无效或已过期"));
        verify(f.client, never()).validateTicket(anyString(), anyString());

        // 缺少 ticket
        when(f.stateStore.consume("s2")).thenReturn("/");
        String missingTicket = f.service.handleCallback("s2", "", "https://cb");
        assertTrue(java.net.URLDecoder.decode(missingTicket, StandardCharsets.UTF_8).contains("缺少统一身份认证票据"));

        // 票据校验失败
        when(f.stateStore.consume("s3")).thenReturn("/");
        when(f.client.validateTicket("ST-bad", "https://cb?state=s3"))
                .thenThrow(new BusinessException(ErrorCode.SSO_ERROR, "统一身份认证票据无效或已过期"));
        String badTicket = f.service.handleCallback("s3", "ST-bad", "https://cb");
        assertTrue(java.net.URLDecoder.decode(badTicket, StandardCharsets.UTF_8).contains("票据无效或已过期"));
        verify(f.accountService, never()).findOrCreateFromSso(any(), any(), any(), any());
        verify(f.loginCodeStore, never()).create(anyLong());

        // 未预期异常
        when(f.stateStore.consume("s4")).thenReturn("/");
        when(f.client.validateTicket("ST-err", "https://cb?state=s4")).thenThrow(new IllegalStateException("boom"));
        String unexpected = f.service.handleCallback("s4", "ST-err", "https://cb");
        assertTrue(java.net.URLDecoder.decode(unexpected, StandardCharsets.UTF_8).contains("登录失败，请稍后重试"));

        // 模拟模式
        Fixture mockFixture = new Fixture("mock");
        String mockRedirect = mockFixture.service.handleCallback("s", "ST", "https://cb");
        assertTrue(java.net.URLDecoder.decode(mockRedirect, StandardCharsets.UTF_8).contains("未启用真实统一身份认证"));
    }

    @Test
    void callbackRejectsSsoUserWithoutStudentNo() {
        Fixture f = new Fixture("cas");
        when(f.stateStore.consume("s5")).thenReturn("/");
        when(f.client.validateTicket("ST-5", "https://cb?state=s5")).thenReturn(new SsoUser(" ", "张三", null, null));
        String redirect = f.service.handleCallback("s5", "ST-5", "https://cb");
        assertTrue(java.net.URLDecoder.decode(redirect, StandardCharsets.UTF_8).contains("未返回有效学号"));
        verify(f.loginCodeStore, never()).create(any());
    }

    @Test
    void redirectSanitizerOnlyAllowsLocalPaths() {
        assertEquals("/", SsoService.sanitizeRedirect(null));
        assertEquals("/", SsoService.sanitizeRedirect(""));
        assertEquals("/", SsoService.sanitizeRedirect("//evil.com"));
        assertEquals("/", SsoService.sanitizeRedirect("https://evil.com"));
        assertEquals("/", SsoService.sanitizeRedirect("/\\evil.com"));
        assertEquals("/", SsoService.sanitizeRedirect("/a\r\nb"));
        assertEquals("/calendar?tab=week", SsoService.sanitizeRedirect("  /calendar?tab=week  "));
        assertEquals("/notes", SsoService.sanitizeRedirect("/notes"));
    }
}
