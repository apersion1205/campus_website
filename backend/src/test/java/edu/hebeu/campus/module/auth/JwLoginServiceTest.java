package edu.hebeu.campus.module.auth;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.JwProperties;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.auth.service.JwLoginService;
import edu.hebeu.campus.module.auth.service.LoginCodeStore;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwLoginServiceTest {

    private static final long USER_ID = 9L;

    private final JwAdapter adapter = mock(JwAdapter.class);
    private final UserAccountService accountService = mock(UserAccountService.class);
    private final LoginCodeStore loginCodeStore = mock(LoginCodeStore.class);
    private JwProperties zfProperties;
    private JwLoginService zfService;

    @BeforeEach
    void setUp() {
        zfProperties = new JwProperties("zf", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        zfService = new JwLoginService(adapter, zfProperties, accountService, loginCodeStore);

        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setStudentNo("230210207");
        when(accountService.findOrCreateFromSso(anyString(), any(), any(), any())).thenReturn(user);
        when(accountService.requireActiveUser(USER_ID)).thenReturn(user);
        when(loginCodeStore.create(USER_ID)).thenReturn("one-time-code");
    }

    @Test
    void enabledOnlyInZfMode() {
        assertTrue(zfService.isEnabled());
        JwProperties mockProperties = new JwProperties("mock", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        JwLoginService mockService = new JwLoginService(adapter, mockProperties, accountService, loginCodeStore);
        assertFalse(mockService.isEnabled());
    }

    @Test
    void successfulJwLoginBindsSessionAndReturnsLoginCode() {
        LoginCodeResponse response = zfService.login(" 230210207 ", "secret");

        assertEquals("one-time-code", response.code());
        verify(accountService).findOrCreateFromSso("230210207", null, null, null);
        verify(accountService).requireActiveUser(USER_ID);
        verify(adapter).bind(USER_ID, "230210207", "secret");
        verify(loginCodeStore).create(USER_ID);
    }

    @Test
    void wrongPasswordFailsWithoutIssuingLoginCode() {
        BusinessException wrong = new BusinessException(ErrorCode.BAD_REQUEST, "教务账号或密码错误");
        doThrow(wrong).when(adapter).bind(anyLong(), anyString(), anyString());

        BusinessException ex = assertThrows(BusinessException.class, () -> zfService.login("230210207", "bad"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(loginCodeStore, never()).create(anyLong());
    }

    @Test
    void unavailableJwPropagatesWithoutIssuingLoginCode() {
        doThrow(new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用"))
                .when(adapter).bind(anyLong(), anyString(), anyString());

        BusinessException ex = assertThrows(BusinessException.class, () -> zfService.login("230210207", "secret"));
        assertEquals(ErrorCode.JW_UNAVAILABLE, ex.getErrorCode());
        verify(loginCodeStore, never()).create(anyLong());
    }

    @Test
    void disabledAccountCannotLogin() {
        when(accountService.requireActiveUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.ACCOUNT_DISABLED));

        BusinessException ex = assertThrows(BusinessException.class, () -> zfService.login("230210207", "secret"));
        assertEquals(ErrorCode.ACCOUNT_DISABLED, ex.getErrorCode());
        verify(adapter, never()).bind(anyLong(), anyString(), anyString());
        verify(loginCodeStore, never()).create(anyLong());
    }

    @Test
    void rejectsBlankCredentialsAndMockMode() {
        BusinessException noAccount = assertThrows(BusinessException.class, () -> zfService.login("  ", "secret"));
        assertEquals(ErrorCode.BAD_REQUEST, noAccount.getErrorCode());
        BusinessException noPassword = assertThrows(BusinessException.class, () -> zfService.login("230210207", ""));
        assertEquals(ErrorCode.BAD_REQUEST, noPassword.getErrorCode());
        verify(adapter, never()).bind(anyLong(), anyString(), anyString());

        JwProperties mockProperties = new JwProperties("mock", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        JwLoginService mockService = new JwLoginService(adapter, mockProperties, accountService, loginCodeStore);
        BusinessException notEnabled = assertThrows(BusinessException.class, () -> mockService.login("230210207", "secret"));
        assertEquals(ErrorCode.BAD_REQUEST, notEnabled.getErrorCode());
        verify(accountService, never()).findOrCreateFromSso(anyString(), any(), any(), any());
    }
}
