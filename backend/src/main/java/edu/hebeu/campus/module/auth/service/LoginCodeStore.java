package edu.hebeu.campus.module.auth.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * 一次性登录码：统一身份认证回调成功后生成（60 秒有效），前端用其换取 JWT，避免令牌出现在 URL 中。
 */
@Component
public class LoginCodeStore {

    private static final String KEY_PREFIX = "auth:login-code:";
    private static final Duration TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate redis;

    public LoginCodeStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String create(Long userId) {
        String code = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(KEY_PREFIX + code, String.valueOf(userId), TTL);
        return code;
    }

    /**
     * 读取并立即删除，保证一次性使用；无效或过期返回 null。
     */
    public Long consume(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String value = redis.opsForValue().getAndDelete(KEY_PREFIX + code);
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
