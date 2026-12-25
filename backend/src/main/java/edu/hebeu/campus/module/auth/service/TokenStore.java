package edu.hebeu.campus.module.auth.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Redis 中的令牌状态：每个用户仅保留一个有效的 Refresh Token jti（支持轮换与吊销），
 * 以及登出后的 Access Token 黑名单。
 */
@Component
public class TokenStore {

    private static final String REFRESH_KEY_PREFIX = "auth:refresh:";
    private static final String BLACKLIST_KEY_PREFIX = "auth:blacklist:";
    private static final String DISABLED_KEY_PREFIX = "auth:disabled:";

    private final StringRedisTemplate redis;

    public TokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void saveRefresh(Long userId, String jti, Duration ttl) {
        redis.opsForValue().set(REFRESH_KEY_PREFIX + userId, jti, ttl);
    }

    public boolean isRefreshValid(Long userId, String jti) {
        String current = redis.opsForValue().get(REFRESH_KEY_PREFIX + userId);
        return current != null && current.equals(jti);
    }

    public void clearRefresh(Long userId) {
        redis.delete(REFRESH_KEY_PREFIX + userId);
    }

    public void blacklist(String jti, Duration ttl) {
        if (jti == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return;
        }
        redis.opsForValue().set(BLACKLIST_KEY_PREFIX + jti, "1", ttl);
    }

    public boolean isBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        return Boolean.TRUE.equals(redis.hasKey(BLACKLIST_KEY_PREFIX + jti));
    }

    /** 账号被管理员禁用：标记后已签发的 Access Token 立即失效 */
    public void disableUser(Long userId) {
        if (userId != null) {
            redis.opsForValue().set(DISABLED_KEY_PREFIX + userId, "1");
        }
    }

    public void enableUser(Long userId) {
        if (userId != null) {
            redis.delete(DISABLED_KEY_PREFIX + userId);
        }
    }

    public boolean isUserDisabled(Long userId) {
        return userId != null && Boolean.TRUE.equals(redis.hasKey(DISABLED_KEY_PREFIX + userId));
    }
}
