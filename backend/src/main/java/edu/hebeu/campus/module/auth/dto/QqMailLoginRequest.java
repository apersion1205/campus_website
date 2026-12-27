package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * QQ 邮箱验证码登录请求。
 */
public record QqMailLoginRequest(
        @NotBlank(message = "请输入 QQ 号")
        @Pattern(regexp = "^[1-9][0-9]{4,10}$", message = "QQ 号应为 5-11 位数字且不以 0 开头") String qq,
        @NotBlank(message = "请输入验证码")
        @Pattern(regexp = "^[0-9]{6}$", message = "请输入 6 位数字验证码") String code) {
}
