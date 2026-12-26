package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 正版/付费资源个人凭证加密配置，对应 campus.paid.*。
 *
 * @param credentialKey 用户个人令牌/授权凭证落库加密密钥（AES-GCM，生产环境务必通过环境变量覆盖）
 */
@ConfigurationProperties(prefix = "campus.paid")
public record PaidResourceProperties(String credentialKey, Boolean allowPrivateNetwork) {

    public boolean allowPrivateNetworkOrDefault() {
        return allowPrivateNetwork != null && allowPrivateNetwork;
    }

    public String credentialKeyOrDefault() {
        return credentialKey == null || credentialKey.isBlank()
                ? "dev-only-paid-credential-key-please-change-in-production-0123456789"
                : credentialKey;
    }
}
