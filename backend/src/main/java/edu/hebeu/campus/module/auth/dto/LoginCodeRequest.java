package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginCodeRequest(@NotBlank(message = "登录凭证不能为空") String code) {
}
