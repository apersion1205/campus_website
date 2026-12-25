package edu.hebeu.campus.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * JWT 配置，对应 application.yml 中的 campus.jwt.*。
 */
@ConfigurationProperties(prefix = "campus.jwt")
public record JwtProperties(
        String secret,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        String issuer) {
}
