package edu.hebeu.campus.config;

import edu.hebeu.campus.module.auth.sso.CasSsoClient;
import edu.hebeu.campus.module.auth.sso.SsoClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 统一身份认证客户端：标准 CAS 协议实现。
 */
@Configuration
public class SsoConfig {

    @Bean
    public SsoClient ssoClient(SsoProperties properties) {
        return new CasSsoClient(properties);
    }
}
