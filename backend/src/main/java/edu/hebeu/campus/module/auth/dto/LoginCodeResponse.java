package edu.hebeu.campus.module.auth.dto;

/**
 * 登录成功返回的一次性登录码（60 秒有效），前端用其调用 /auth/token 换取 JWT。
 */
public record LoginCodeResponse(String code) {
}
