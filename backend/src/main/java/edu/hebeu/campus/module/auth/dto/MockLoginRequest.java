package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 开发/演示环境模拟登录请求（替代统一身份认证返回的学号信息）。
 */
public record MockLoginRequest(
        @NotBlank(message = "学号不能为空")
        @Pattern(regexp = "\\d{6,12}", message = "学号应为 6-12 位数字")
        String studentNo,
        String realName) {
}
