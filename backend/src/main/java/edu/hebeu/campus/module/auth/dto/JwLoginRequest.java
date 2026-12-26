package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 正方教务账号登录请求：以正方 V9 教务系统能否登录作为本平台登录依据。
 */
public record JwLoginRequest(
        @NotBlank(message = "教务账号不能为空")
        @Size(max = 32, message = "教务账号过长")
        String username,
        @NotBlank(message = "教务密码不能为空")
        @Size(max = 128, message = "教务密码过长")
        String password) {
}
