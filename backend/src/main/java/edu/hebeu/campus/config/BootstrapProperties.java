package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 启动引导配置，对应 campus.bootstrap.*。
 *
 * @param adminStudentNo 引导管理员学号：该学号首次通过统一身份认证登录时自动授予 ADMIN 角色
 */
@ConfigurationProperties(prefix = "campus.bootstrap")
public record BootstrapProperties(String adminStudentNo) {
}
