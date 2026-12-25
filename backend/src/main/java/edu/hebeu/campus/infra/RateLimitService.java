package edu.hebeu.campus.infra;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 基于 Redis SET NX EX 的简单限流：在窗口期内只允许第一次请求通过。
 */
@Service
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * @return true 表示本次请求被允许；false 表示窗口期内已请求过，需要拒绝
     */
    public boolean tryAcquire(String key, Duration window) {
        Boolean ok = redisTemplate.opsForValue().setIfAbsent("rate:" + key, "1", window);
        return Boolean.TRUE.equals(ok);
    }
}
