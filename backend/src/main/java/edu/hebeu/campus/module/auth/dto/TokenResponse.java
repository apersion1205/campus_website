package edu.hebeu.campus.module.auth.dto;

/**
 * 登录令牌响应：Access Token 短期有效，Refresh Token 用于续期（每次刷新都会轮换）。
 */
public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
