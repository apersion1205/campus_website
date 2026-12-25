package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.infra.RateLimitService;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.service.JwAutoSyncJob;
import edu.hebeu.campus.module.jw.service.JwService;
import edu.hebeu.campus.module.jw.service.MockJwAdapter;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyAnnouncement;
import edu.hebeu.campus.module.message.service.NotificationPushService;
import edu.hebeu.campus.security.JwtAuthenticationFilter;
import edu.hebeu.campus.security.JwtService;
import edu.hebeu.campus.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证存储（TokenStore / LoginCodeStore）、JWT 过滤器、限流、推送、定时任务、模拟教务与公告推送等支撑类单元测试。
 */
class AuthStoresAndSupportTest {

    // ---------- TokenStore ----------

    @Test
    @SuppressWarnings("unchecked")
    void tokenStoreRefreshAndBlacklist() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        TokenStore store = new TokenStore(redis);

        store.saveRefresh(1L, "jti-1", Duration.ofDays(7));
        verify(ops).set("auth:refresh:1", "jti-1", Duration.ofDays(7));

        when(ops.get("auth:refresh:1")).thenReturn("jti-1");
        assertTrue(store.isRefreshValid(1L, "jti-1"));
        assertFalse(store.isRefreshValid(1L, "jti-2"));
        when(ops.get("auth:refresh:2")).thenReturn(null);
        assertFalse(store.isRefreshValid(2L, "jti-1"));

        store.clearRefresh(1L);
        verify(redis).delete("auth:refresh:1");

        store.blacklist("jti-x", Duration.ofMinutes(5));
        verify(ops).set("auth:blacklist:jti-x", "1", Duration.ofMinutes(5));
        store.blacklist("jti-x", Duration.ZERO);
        store.blacklist("jti-x", Duration.ofSeconds(-1));
        store.blacklist(null, Duration.ofMinutes(5));
        store.blacklist("jti-x", null);

        when(redis.hasKey("auth:blacklist:jti-x")).thenReturn(true);
        assertTrue(store.isBlacklisted("jti-x"));
        assertFalse(store.isBlacklisted(null));
        when(redis.hasKey("auth:blacklist:other")).thenReturn(false);
        assertFalse(store.isBlacklisted("other"));
    }

    // ---------- LoginCodeStore ----------

    @Test
    @SuppressWarnings("unchecked")
    void loginCodeStoreCreatesConsumesOnce() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        LoginCodeStore store = new LoginCodeStore(redis);

        String code = store.create(9L);
        assertNotNull(code);
        assertEquals(32, code.length());
        verify(ops).set(eq("auth:login-code:" + code), eq("9"), eq(Duration.ofSeconds(60)));

        when(ops.getAndDelete("auth:login-code:" + code)).thenReturn("9");
        assertEquals(9L, store.consume(code));
        // 第二次已被删除
        when(ops.getAndDelete("auth:login-code:" + code)).thenReturn(null);
        assertNull(store.consume(code));
        assertNull(store.consume(null));
        assertNull(store.consume("  "));

        when(ops.getAndDelete("auth:login-code:bad")).thenReturn("not-a-number");
        assertNull(store.consume("bad"));
    }

    // ---------- JwtAuthenticationFilter ----------

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtFilterAuthenticatesValidAccessToken() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        TokenStore tokenStore = mock(TokenStore.class);
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-1");
        when(claims.getSubject()).thenReturn("7");
        when(claims.get(JwtService.CLAIM_TYPE, String.class)).thenReturn(JwtService.TYPE_ACCESS);
        when(claims.get(JwtService.CLAIM_ROLES)).thenReturn(List.of("USER"));
        when(claims.get(JwtService.CLAIM_PERMISSIONS)).thenReturn(List.of("hole:moderate"));
        when(jwtService.parse("token")).thenReturn(claims);
        when(tokenStore.isBlacklisted("jti-1")).thenReturn(false);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, tokenStore);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        LoginUser principal = (LoginUser) auth.getPrincipal();
        assertEquals(7L, principal.id());
        assertEquals(List.of("hole:moderate"), principal.permissions());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("hole:moderate")));
    }

    @Test
    void jwtFilterIgnoresBlacklistedNonAccessInvalidAndMissingTokens() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        TokenStore tokenStore = mock(TokenStore.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, tokenStore);

        // 无 Authorization 头
        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 黑名单令牌
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-b");
        when(claims.get(JwtService.CLAIM_TYPE, String.class)).thenReturn(JwtService.TYPE_ACCESS);
        when(jwtService.parse("blacklisted")).thenReturn(claims);
        when(tokenStore.isBlacklisted("jti-b")).thenReturn(true);
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.addHeader("Authorization", "Bearer blacklisted");
        filter.doFilter(req1, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 非 Access Token（Refresh）
        Claims refreshClaims = mock(Claims.class);
        when(refreshClaims.getId()).thenReturn("jti-r");
        when(refreshClaims.get(JwtService.CLAIM_TYPE, String.class)).thenReturn(JwtService.TYPE_REFRESH);
        when(jwtService.parse("refresh-token")).thenReturn(refreshClaims);
        MockHttpServletRequest req2 = new MockHttpServletRequest();
        req2.addHeader("Authorization", "Bearer refresh-token");
        filter.doFilter(req2, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 解析异常
        when(jwtService.parse("broken")).thenThrow(new JwtException("bad"));
        MockHttpServletRequest req3 = new MockHttpServletRequest();
        req3.addHeader("Authorization", "Bearer broken");
        filter.doFilter(req3, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(req3.getAttribute("jwt.error"));
    }

    // ---------- RateLimitService ----------

    @Test
    @SuppressWarnings("unchecked")
    void rateLimitUsesRedisSetIfAbsent() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent("rate:hole:post:1", "1", Duration.ofSeconds(60))).thenReturn(true, false);
        RateLimitService service = new RateLimitService(redis);

        assertTrue(service.tryAcquire("hole:post:1", Duration.ofSeconds(60)));
        assertFalse(service.tryAcquire("hole:post:1", Duration.ofSeconds(60)));
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(null);
        assertFalse(service.tryAcquire("x", Duration.ofSeconds(1)));
    }

    // ---------- NotificationPushService ----------

    @Test
    void notificationPushSendsUserAndBroadcastAndSwallowsErrors() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        NotificationPushService service = new NotificationPushService(template);
        NotifyAnnouncement payload = new NotifyAnnouncement("ANNOUNCEMENT", 1L, "标题");

        service.pushToUser(7L, payload);
        verify(template).convertAndSendToUser("7", "/queue/notify", payload);

        service.broadcastAnnouncement(payload);
        verify(template).convertAndSend("/topic/announcement", payload);

        doThrow(new RuntimeException("broker down")).when(template).convertAndSendToUser(anyString(), anyString(), any(Object.class));
        doThrow(new RuntimeException("broker down")).when(template).convertAndSend(anyString(), any(Object.class));
        service.pushToUser(7L, payload);
        service.broadcastAnnouncement(payload);
    }

    // ---------- JwAutoSyncJob ----------

    @Test
    void autoSyncJobDelegatesToJwService() {
        JwService jwService = mock(JwService.class);
        when(jwService.autoSyncAll()).thenReturn(2);
        new JwAutoSyncJob(jwService).syncExams();
        verify(jwService).autoSyncAll();
    }

    @Test
    @SuppressWarnings("unchecked")
    void tokenStoreDisabledUserFlag() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        TokenStore store = new TokenStore(redis);

        store.disableUser(7L);
        verify(ops).set("auth:disabled:7", "1");
        when(redis.hasKey("auth:disabled:7")).thenReturn(true);
        assertTrue(store.isUserDisabled(7L));

        store.enableUser(7L);
        verify(redis).delete("auth:disabled:7");
        assertFalse(store.isUserDisabled(null));
        store.disableUser(null);
        store.enableUser(null);
    }

    @Test
    void jwtFilterRejectsTokenOfDisabledUser() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        TokenStore tokenStore = mock(TokenStore.class);
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-d");
        when(claims.getSubject()).thenReturn("7");
        when(claims.get(JwtService.CLAIM_TYPE, String.class)).thenReturn(JwtService.TYPE_ACCESS);
        when(jwtService.parse("token")).thenReturn(claims);
        when(tokenStore.isBlacklisted("jti-d")).thenReturn(false);
        when(tokenStore.isUserDisabled(7L)).thenReturn(true);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, tokenStore);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(request.getAttribute("jwt.error"));
    }

    // ---------- MockJwAdapter ----------

    @Test
    void mockJwAdapterProvidesDeterministicDataAndRejectsBind() {
        MockJwAdapter adapter = new MockJwAdapter();
        assertEquals("mock", adapter.code());
        assertFalse(adapter.requiresBinding());
        assertTrue(adapter.isBound(1L));
        adapter.unbind(1L);

        List<JwExam> exams = adapter.fetchExams(1L);
        List<JwCourse> courses = adapter.fetchTimetable(1L);
        List<JwGrade> grades = adapter.fetchGrades(1L);
        assertEquals(3, exams.size());
        assertEquals(1, exams.stream().filter(e -> "MAKEUP".equals(e.eventType())).count());
        assertEquals(5, courses.size());
        assertEquals(6, grades.size());
        assertTrue(courses.get(0).jwId().contains("1"));
        assertEquals(courses.size(), adapter.fetchTimetable(1L, 2026, 3).size());
        assertEquals(grades.size(), adapter.fetchGrades(1L, 2026, 3).size());

        BusinessException ex = assertThrows(BusinessException.class, () -> adapter.bind(1L, "u", "p"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }
}
