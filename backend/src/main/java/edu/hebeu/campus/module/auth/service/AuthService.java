package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.TokenResponse;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import edu.hebeu.campus.security.JwtService;
import edu.hebeu.campus.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 登录令牌生命周期的核心逻辑：签发、一次性码换令牌、刷新轮换、登出吊销与当前用户信息。
 */
@Service
public class AuthService {

    private final JwtService jwtService;
    private final TokenStore tokenStore;
    private final LoginCodeStore loginCodeStore;
    private final UserAccountService accountService;

    public AuthService(JwtService jwtService,
                       TokenStore tokenStore,
                       LoginCodeStore loginCodeStore,
                       UserAccountService accountService) {
        this.jwtService = jwtService;
        this.tokenStore = tokenStore;
        this.loginCodeStore = loginCodeStore;
        this.accountService = accountService;
    }

    public TokenResponse issueTokens(Long userId) {
        SysUser user = accountService.requireActiveUser(userId);
        LoginUser loginUser = accountService.loadLoginUser(user.getId());
        String accessToken = jwtService.generateAccessToken(user.getId(), loginUser.roles(), loginUser.permissions());
        String refreshToken = jwtService.generateRefreshToken(user.getId());
        Claims refreshClaims = jwtService.parse(refreshToken);
        tokenStore.saveRefresh(user.getId(), refreshClaims.getId(), jwtService.properties().refreshTokenTtl());
        long expiresIn = jwtService.properties().accessTokenTtl().toSeconds();
        return new TokenResponse(accessToken, refreshToken, "Bearer", expiresIn);
    }

    /**
     * 用统一身份认证回调后产生的一次性码换取令牌。
     */
    public TokenResponse redeemLoginCode(String code) {
        Long userId = loginCodeStore.consume(code);
        if (userId == null) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "登录凭证无效或已过期，请重新登录");
        }
        return issueTokens(userId);
    }

    /**
     * 使用 Refresh Token 换取新的令牌对；旧 Refresh Token 因 jti 被替换而立即失效（轮换）。
     */
    public TokenResponse refresh(String refreshToken) {
        Claims claims = parseQuietly(refreshToken);
        if (claims == null || !JwtService.TYPE_REFRESH.equals(claims.get(JwtService.CLAIM_TYPE, String.class))) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "刷新令牌无效或已过期");
        }
        long userId;
        try {
            userId = Long.parseLong(claims.getSubject());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "刷新令牌无效");
        }
        if (!tokenStore.isRefreshValid(userId, claims.getId())) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "刷新令牌已失效，请重新登录");
        }
        return issueTokens(userId);
    }

    /**
     * 登出：将当前 Access Token 加入黑名单直至过期，并清除该用户的 Refresh Token。
     */
    public void logout(LoginUser principal, String accessToken) {
        if (accessToken != null && !accessToken.isBlank()) {
            Claims claims = parseQuietly(accessToken);
            if (claims != null && claims.getExpiration() != null) {
                long ttlMillis = claims.getExpiration().getTime() - System.currentTimeMillis();
                if (ttlMillis > 0) {
                    tokenStore.blacklist(claims.getId(), Duration.ofMillis(ttlMillis));
                }
            }
        }
        if (principal != null) {
            tokenStore.clearRefresh(principal.id());
        }
    }

    public UserMeResponse me(Long userId) {
        SysUser user = accountService.requireActiveUser(userId);
        LoginUser loginUser = accountService.loadLoginUser(userId);
        return new UserMeResponse(
                user.getId(),
                user.getStudentNo(),
                user.getNickname(),
                user.getRealName(),
                user.getCollege(),
                user.getMajor(),
                user.getAvatarUrl(),
                user.getQq(),
                user.getSignature(),
                user.getShowCollegeMajor() == null || user.getShowCollegeMajor() != 0,
                user.getShowActivity() == null || user.getShowActivity() != 0,
                loginUser.roles(),
                loginUser.permissions());
    }

    private Claims parseQuietly(String token) {
        try {
            return jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }
}
