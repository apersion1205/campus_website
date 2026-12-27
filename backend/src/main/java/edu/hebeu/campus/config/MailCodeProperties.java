package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * QQ 邮箱登录验证码配置，对应 campus.mail-code.*。
 *
 * @param codeTtl           验证码有效期
 * @param resendInterval    同一 QQ 号两次发送的最小间隔
 * @param maxPerHour        同一 QQ 号每小时最多发送次数
 * @param maxVerifyAttempts 单个验证码允许的最大错误尝试次数
 */
@ConfigurationProperties(prefix = "campus.mail-code")
public record MailCodeProperties(
        Duration codeTtl,
        Duration resendInterval,
        Integer maxPerHour,
        Integer maxVerifyAttempts) {

    public Duration codeTtlOrDefault() {
        return codeTtl == null || codeTtl.isNegative() || codeTtl.isZero() ? Duration.ofMinutes(5) : codeTtl;
    }

    public Duration resendIntervalOrDefault() {
        return resendInterval == null || resendInterval.isNegative() || resendInterval.isZero()
                ? Duration.ofSeconds(60) : resendInterval;
    }

    public int maxPerHourOrDefault() {
        return maxPerHour == null || maxPerHour <= 0 ? 5 : maxPerHour;
    }

    public int maxVerifyAttemptsOrDefault() {
        return maxVerifyAttempts == null || maxVerifyAttempts <= 0 ? 5 : maxVerifyAttempts;
    }
}
