package edu.hebeu.campus.config;

import edu.hebeu.campus.module.auth.sso.CasSsoClient;
import edu.hebeu.campus.module.auth.sso.MockSsoClient;
import edu.hebeu.campus.module.auth.sso.SsoClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 统一身份认证客户端路由：campus.sso.mode=cas 使用标准 CAS 协议实现，否则为模拟占位实现。
 */
@Configuration
public class SsoConfig {

    @Bean
    public SsoClient ssoClient(SsoProperties properties) {
        return properties.isCasMode() ? new CasSsoClient(properties) : new MockSsoClient();
    }
}
