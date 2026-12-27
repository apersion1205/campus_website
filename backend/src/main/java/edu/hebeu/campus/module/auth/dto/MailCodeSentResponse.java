package edu.hebeu.campus.module.auth.dto;

/**
 * 验证码发送结果。
 */
public record MailCodeSentResponse(String emailHint, int cooldownSeconds, int expiresInSeconds) {
}
