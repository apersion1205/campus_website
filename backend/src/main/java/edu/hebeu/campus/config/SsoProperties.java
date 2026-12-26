package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 统一身份认证配置，对应 application.yml 中的 campus.sso.*。
 *
 * @param mode                  mock（开发模拟）或 cas（真实统一身份认证，按 CAS 协议实现）
 * @param mockEnabled           dev 模拟登录开关（与 mode 独立，生产必须 false）
 * @param casBaseUrl            认证服务器地址（如 https://cas.hebeu.edu.cn）
 * @param casLoginPath          登录页路径（Apereo CAS 默认 /authserver/login）
 * @param casValidatePath       票据校验路径（默认 /authserver/serviceValidate，返回 CAS XML）
 * @param callbackUrl           后端回调地址（为空时按当前请求 Host 自动推导 /api/v1/auth/sso/callback）
 * @param frontendLoginUrl      登录失败/状态失效时前端跳转登录页地址
 * @param frontendCallbackUrl   认证成功后前端接收一次性登录码的地址（/auth/callback）
 */
@ConfigurationProperties(prefix = "campus.sso")
public record SsoProperties(
        String mode,
        Boolean mockEnabled,
        String casBaseUrl,
        String casLoginPath,
        String casValidatePath,
        String callbackUrl,
        String frontendLoginUrl,
        String frontendCallbackUrl) {

    public boolean isCasMode() {
        return "cas".equalsIgnoreCase(mode);
    }

    public String casBaseUrlOrDefault() {
        return blankToDefault(casBaseUrl, "https://cas.hebeu.edu.cn");
    }

    public String casLoginPathOrDefault() {
        return blankToDefault(casLoginPath, "/authserver/login");
    }

    public String casValidatePathOrDefault() {
        return blankToDefault(casValidatePath, "/authserver/serviceValidate");
    }

    public String frontendLoginUrlOrDefault() {
        return blankToDefault(frontendLoginUrl, "http://localhost:5173/login");
    }

    public String frontendCallbackUrlOrDefault() {
        return blankToDefault(frontendCallbackUrl, "http://localhost:5173/auth/callback");
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
