package edu.hebeu.campus.config;

import edu.hebeu.campus.module.jw.service.JwAdapter;
import edu.hebeu.campus.module.jw.service.MockJwAdapter;
import edu.hebeu.campus.module.jw.service.ZfV9JwAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 教务适配器路由：campus.jw.mode=mock 使用 MockJwAdapter，=zf 使用 ZfV9JwAdapter。
 */
@Configuration
public class JwConfig {

    @Bean
    @Primary
    public JwAdapter activeJwAdapter(JwProperties properties, MockJwAdapter mockJwAdapter, ZfV9JwAdapter zfV9JwAdapter) {
        return properties.isZfMode() ? zfV9JwAdapter : mockJwAdapter;
    }
}
