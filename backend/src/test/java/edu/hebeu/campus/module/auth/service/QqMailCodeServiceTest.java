package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.MailCodeProperties;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.auth.dto.MailCodeSentResponse;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QqMailCodeServiceTest {

    private static final long USER_ID = 9L;
    private static final String QQ = "123456789";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> ops = mock(ValueOperations.class);
    private final UserAccountService accountService = mock(UserAccountService.class);
    private final LoginCodeStore loginCodeStore = mock(LoginCodeStore.class);
    private final MailCodeMailer mailer = mock(MailCodeMailer.class);
    private final MailCodeProperties properties = new MailCodeProperties(
            Duration.ofMinutes(5), Duration.ofSeconds(60), 5, 5);
    private final QqMailCodeService service = new QqMailCodeService(redis, accountService, loginCodeStore, mailer, properties);

    private SysUser user;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(ops);
        user = new SysUser();
        user.setId(USER_ID);
        user.setQq(QQ);
        when(accountService.findByQq(QQ)).thenReturn(user);
        when(accountService.requireActiveUser(USER_ID)).thenReturn(user);
        when(mailer.isConfigured()).thenReturn(true);
    }

    @Test
    void sendLoginCodeStoresCodeAndSendsMailToQqMailbox() {
        when(ops.setIfAbsent(eq("auth:qqmail:cooldown:" + QQ), eq("1"), eq(Duration.ofSeconds(60)))).thenReturn(true);
        when(ops.increment("auth:qqmail:hourly:" + QQ)).thenReturn(1L);

        MailCodeSentResponse response = service.sendLoginCode(" " + QQ + " ");

        assertEquals("12****89@qq.com", response.emailHint());
        assertEquals(60, response.cooldownSeconds());
        assertEquals(300, response.expiresInSeconds());
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendLoginCode(eq(QQ + "@qq.com"), codeCaptor.capture(), eq(Duration.ofMinutes(5)));
        String code = codeCaptor.getValue();
        assertEquals(6, code.length());
        verify(ops).set("auth:qqmail:code:" + QQ, code, Duration.ofMinutes(5));
        verify(ops).setIfAbsent("auth:qqmail:cooldown:" + QQ, "1", Duration.ofSeconds(60));
        verify(redis).expire("auth:qqmail:hourly:" + QQ, Duration.ofHours(1));
        verify(redis).delete("auth:qqmail:attempts:" + QQ);
    }

    @Test
    void sendLoginCodeRejectsUnboundDisabledUnconfiguredAndRateLimited() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.sendLoginCode("0123")).getErrorCode());
        when(accountService.findByQq("987654321")).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.sendLoginCode("987654321")).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.sendLoginCode("987654321")).getErrorCode());
        verify(mailer, never()).sendLoginCode(anyString(), anyString(), any());

        when(mailer.isConfigured()).thenReturn(false);
        assertEquals(ErrorCode.EXTERNAL_UNAVAILABLE, assertThrows(BusinessException.class,
                () -> service.sendLoginCode(QQ)).getErrorCode());

        when(mailer.isConfigured()).thenReturn(true);
        when(ops.setIfAbsent(anyString(), eq("1"), any())).thenReturn(false);
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, assertThrows(BusinessException.class,
                () -> service.sendLoginCode(QQ)).getErrorCode());

        when(ops.setIfAbsent(anyString(), eq("1"), any())).thenReturn(true);
        when(ops.increment(anyString())).thenReturn(6L);
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, assertThrows(BusinessException.class,
                () -> service.sendLoginCode(QQ)).getErrorCode());
        verify(redis).delete("auth:qqmail:cooldown:" + QQ);
    }

    @Test
    void sendLoginCodeReleasesLimitsWhenMailSendingFails() {
        when(ops.setIfAbsent(anyString(), eq("1"), any())).thenReturn(true);
        when(ops.increment(anyString())).thenReturn(1L);
        doThrow(new RuntimeException("smtp down")).when(mailer).sendLoginCode(anyString(), anyString(), any());

        assertEquals(ErrorCode.EXTERNAL_UNAVAILABLE, assertThrows(BusinessException.class,
                () -> service.sendLoginCode(QQ)).getErrorCode());
        verify(redis).delete("auth:qqmail:cooldown:" + QQ);
        verify(redis).delete("auth:qqmail:code:" + QQ);
    }

    @Test
    void loginWithCorrectCodeIssuesOneTimeLoginCode() {
        when(ops.get("auth:qqmail:code:" + QQ)).thenReturn("123456");
        when(ops.increment("auth:qqmail:attempts:" + QQ)).thenReturn(1L);
        when(loginCodeStore.create(USER_ID)).thenReturn("one-time-code");

        LoginCodeResponse response = service.login(" " + QQ + " ", " 123456 ");

        assertEquals("one-time-code", response.code());
        verify(loginCodeStore).create(USER_ID);
        verify(redis).delete("auth:qqmail:code:" + QQ);
        verify(redis).delete("auth:qqmail:attempts:" + QQ);
        verify(redis).expire("auth:qqmail:attempts:" + QQ, Duration.ofMinutes(5));
    }

    @Test
    void loginRejectsWrongExpiredAndBruteForceCodes() {
        when(ops.get("auth:qqmail:code:" + QQ)).thenReturn("123456");
        when(ops.increment("auth:qqmail:attempts:" + QQ)).thenReturn(1L);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.login(QQ, "654321")).getErrorCode());

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.login(QQ, "abc")).getErrorCode());

        when(ops.increment("auth:qqmail:attempts:" + QQ)).thenReturn(6L);
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, assertThrows(BusinessException.class,
                () -> service.login(QQ, "123456")).getErrorCode());

        when(ops.get("auth:qqmail:code:" + QQ)).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.login(QQ, "123456")).getErrorCode());
        verify(loginCodeStore, never()).create(USER_ID);
    }

    @Test
    void loginRejectsUnboundQqAndDisabledUser() {
        when(accountService.findByQq("987654321")).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.login("987654321", "123456")).getErrorCode());

        when(accountService.requireActiveUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.ACCOUNT_DISABLED));
        assertEquals(ErrorCode.ACCOUNT_DISABLED, assertThrows(BusinessException.class,
                () -> service.login(QQ, "123456")).getErrorCode());
        verify(loginCodeStore, never()).create(USER_ID);
    }

    @Test
    void maskEmailHandlesShortQq() {
        assertEquals("1***@qq.com", QqMailCodeService.maskEmail("1234"));
        assertEquals("12****89@qq.com", QqMailCodeService.maskEmail("123456789"));
        assertEquals(true, service.isEnabled());
    }
}
