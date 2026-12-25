package edu.hebeu.campus.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-at-least-32-bytes-long-123456";

    private final JwtService jwtService = new JwtService(
            new JwtProperties(SECRET, Duration.ofHours(2), Duration.ofDays(7), "campus-website"));

    @Test
    void shouldGenerateAndParseAccessToken() {
        String token = jwtService.generateAccessToken(42L, List.of("USER"), List.of("material:upload"));

        Claims claims = jwtService.parse(token);

        assertEquals("42", claims.getSubject());
        assertEquals(JwtService.TYPE_ACCESS, claims.get(JwtService.CLAIM_TYPE));
        assertEquals("campus-website", claims.getIssuer());
        assertEquals(List.of("USER"), claims.get(JwtService.CLAIM_ROLES));
        assertEquals(List.of("material:upload"), claims.get(JwtService.CLAIM_PERMISSIONS));
        assertNotNull(claims.getId());
        assertNotNull(claims.getExpiration());
    }

    @Test
    void shouldGenerateRefreshTokenWithRefreshType() {
        String token = jwtService.generateRefreshToken(7L);

        Claims claims = jwtService.parse(token);

        assertEquals("7", claims.getSubject());
        assertEquals(JwtService.TYPE_REFRESH, claims.get(JwtService.CLAIM_TYPE));
    }

    @Test
    void shouldRejectTokenSignedWithAnotherKey() {
        JwtService other = new JwtService(new JwtProperties(
                "another-secret-key-at-least-32-bytes-long-9876543210",
                Duration.ofHours(2), Duration.ofDays(7), "campus-website"));
        String token = other.generateAccessToken(1L, List.of(), List.of());

        assertThrows(JwtException.class, () -> jwtService.parse(token));
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtService expiredIssuer = new JwtService(new JwtProperties(
                SECRET, Duration.ofSeconds(-5), Duration.ofSeconds(-5), "campus-website"));
        String token = expiredIssuer.generateAccessToken(1L, List.of("USER"), List.of());

        assertThrows(JwtException.class, () -> jwtService.parse(token));
    }

    @Test
    void shouldRejectTokenFromAnotherIssuer() {
        JwtService otherIssuer = new JwtService(new JwtProperties(
                SECRET, Duration.ofHours(2), Duration.ofDays(7), "another-issuer"));
        String token = otherIssuer.generateAccessToken(1L, List.of(), List.of());

        assertThrows(JwtException.class, () -> jwtService.parse(token));
    }

    @Test
    void shouldRejectTooShortSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtService(
                new JwtProperties("too-short", Duration.ofHours(2), Duration.ofDays(7), "campus-website")));
    }
}
