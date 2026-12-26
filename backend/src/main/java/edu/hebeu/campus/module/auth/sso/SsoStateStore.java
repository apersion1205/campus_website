package edu.hebeu.campus.module.auth.sso;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * 统一身份认证 state 存储：发起登录时生成并写入 Redis（5 分钟有效），回调时一次性校验并删除，防止 CSRF。
 */
@Component
public class SsoStateStore {

    private static final String KEY_PREFIX = "auth:sso-state:";
    private static final Duration TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redis;

    public SsoStateStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String create(String redirectPath) {
        String state = UUID.randomUUID().toString().replace("-", "");
        String redirect = redirectPath == null || redirectPath.isBlank() ? "/" : redirectPath;
        redis.opsForValue().set(KEY_PREFIX + state, redirect, TTL);
        return state;
    }

    /**
     * 校验并消费 state，返回发起登录时记录的站内跳转路径；无效或已过期返回 null。
     */
    public String consume(String state) {
        if (state == null || state.isBlank()) {
            return null;
        }
        return redis.opsForValue().getAndDelete(KEY_PREFIX + state);
    }
}
