package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 发送 QQ 邮箱登录验证码请求。
 */
public record QqMailCodeRequest(
        @NotBlank(message = "请输入 QQ 号")
        @Pattern(regexp = "^[1-9][0-9]{4,10}$", message = "QQ 号应为 5-11 位数字且不以 0 开头") String qq) {
}
