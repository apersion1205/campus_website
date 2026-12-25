package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 教务适配层配置，对应 application.yml 中的 campus.jw.*。
 *
 * @param mode          mock（开发/演示模拟数据）或 zf（正方 V9 真实对接）
 * @param zfBaseUrl     正方 V9 教务系统地址
 * @param sessionKey    教务会话 Cookie 加密密钥（AES-GCM，生产环境务必通过环境变量覆盖）
 * @param sessionTtl    教务会话有效期
 * @param requestTimeout 访问教务系统的超时时间
 * @param autoSyncCron  考试安排自动同步定时任务 Cron（默认每天 07:00）
 */
@ConfigurationProperties(prefix = "campus.jw")
public record JwProperties(
        String mode,
        String zfBaseUrl,
        String sessionKey,
        Duration sessionTtl,
        Duration requestTimeout,
        String autoSyncCron) {

    public boolean isZfMode() {
        return "zf".equalsIgnoreCase(mode);
    }

    public Duration sessionTtlOrDefault() {
        return sessionTtl == null ? Duration.ofHours(1) : sessionTtl;
    }

    public Duration requestTimeoutOrDefault() {
        return requestTimeout == null ? Duration.ofSeconds(10) : requestTimeout;
    }

    public String sessionKeyOrDefault() {
        return sessionKey == null || sessionKey.isBlank()
                ? "dev-only-jw-session-key-please-change-in-production-0123456789"
                : sessionKey;
    }
}
