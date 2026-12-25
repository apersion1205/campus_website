package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.TokenResponse;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import edu.hebeu.campus.security.JwtProperties;
import edu.hebeu.campus.security.JwtService;
import edu.hebeu.campus.security.LoginUser;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final String SECRET = "unit-test-secret-key-at-least-32-bytes-long-123456";
    private static final long USER_ID = 7L;

    private final JwtService jwtService = new JwtService(
            new JwtProperties(SECRET, Duration.ofHours(2), Duration.ofDays(7), "campus-website"));
    private final TokenStore tokenStore = mock(TokenStore.class);
    private final LoginCodeStore loginCodeStore = mock(LoginCodeStore.class);
    private final UserAccountService accountService = mock(UserAccountService.class);
    private final AuthService authService = new AuthService(jwtService, tokenStore, loginCodeStore, accountService);

    private SysUser activeUser;

    @BeforeEach
    void setUp() {
        activeUser = new SysUser();
        activeUser.setId(USER_ID);
        activeUser.setStudentNo("230210207");
        activeUser.setNickname("同学0207");
        activeUser.setStatus(UserAccountService.STATUS_ACTIVE);

        when(accountService.requireActiveUser(USER_ID)).thenReturn(activeUser);
        when(accountService.loadLoginUser(USER_ID))
                .thenReturn(new LoginUser(USER_ID, List.of("USER"), List.of("material:upload")));
    }

    @Test
    void issueTokensStoresRefreshJtiAndReturnsParsableTokens() {
        TokenResponse response = authService.issueTokens(USER_ID);

        Claims access = jwtService.parse(response.accessToken());
        assertEquals("7", access.getSubject());
        assertEquals(JwtService.TYPE_ACCESS, access.get(JwtService.CLAIM_TYPE));
        assertEquals(List.of("USER"), access.get(JwtService.CLAIM_ROLES));
        assertEquals(List.of("material:upload"), access.get(JwtService.CLAIM_PERMISSIONS));

        Claims refresh = jwtService.parse(response.refreshToken());
        assertEquals(JwtService.TYPE_REFRESH, refresh.get(JwtService.CLAIM_TYPE));
        verify(tokenStore).saveRefresh(eq(USER_ID), eq(refresh.getId()), any(Duration.class));

        assertEquals("Bearer", response.tokenType());
        assertEquals(7200, response.expiresIn());
    }

    @Test
    void redeemLoginCodeIssuesTokensForConsumedUser() {
        when(loginCodeStore.consume("code-1")).thenReturn(USER_ID);

        TokenResponse response = authService.redeemLoginCode("code-1");

        assertEquals("7", jwtService.parse(response.accessToken()).getSubject());
    }

    @Test
    void redeemLoginCodeRejectsUnknownCode() {
        when(loginCodeStore.consume("bad")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> authService.redeemLoginCode("bad"));
        assertEquals(ErrorCode.TOKEN_INVALID, ex.getErrorCode());
    }

    @Test
    void refreshIssuesRotatedTokensWhenJtiMatches() {
        String refreshToken = jwtService.generateRefreshToken(USER_ID);
        String oldJti = jwtService.parse(refreshToken).getId();
        when(tokenStore.isRefreshValid(USER_ID, oldJti)).thenReturn(true);

        TokenResponse response = authService.refresh(refreshToken);

        assertEquals("7", jwtService.parse(response.accessToken()).getSubject());
        assertNotEquals(oldJti, jwtService.parse(response.refreshToken()).getId());
        verify(tokenStore).saveRefresh(eq(USER_ID), eq(jwtService.parse(response.refreshToken()).getId()), any(Duration.class));
    }

    @Test
    void refreshRejectsTokenThatWasRotatedOrRevoked() {
        String refreshToken = jwtService.generateRefreshToken(USER_ID);
        when(tokenStore.isRefreshValid(eq(USER_ID), any())).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> authService.refresh(refreshToken));
        assertEquals(ErrorCode.TOKEN_INVALID, ex.getErrorCode());
    }

    @Test
    void refreshRejectsAccessTokenUsedAsRefreshToken() {
        String accessToken = jwtService.generateAccessToken(USER_ID, List.of("USER"), List.of());

        BusinessException ex = assertThrows(BusinessException.class, () -> authService.refresh(accessToken));
        assertEquals(ErrorCode.TOKEN_INVALID, ex.getErrorCode());
    }

    @Test
    void logoutBlacklistsAccessTokenAndClearsRefresh() {
        String accessToken = jwtService.generateAccessToken(USER_ID, List.of("USER"), List.of());
        String jti = jwtService.parse(accessToken).getId();

        authService.logout(new LoginUser(USER_ID, List.of("USER"), List.of()), accessToken);

        verify(tokenStore).blacklist(eq(jti), any(Duration.class));
        verify(tokenStore).clearRefresh(USER_ID);
    }

    @Test
    void meReturnsProfileWithRolesAndPermissions() {
        UserMeResponse me = authService.me(USER_ID);

        assertEquals(USER_ID, me.id());
        assertEquals("230210207", me.studentNo());
        assertEquals(List.of("USER"), me.roles());
        assertEquals(List.of("material:upload"), me.permissions());
    }
}
