package edu.hebeu.campus.module.auth.dto;

import java.util.List;

/**
 * 当前登录用户信息。studentNo / realName 仅返回给本人。
 */
public record UserMeResponse(
        Long id,
        String studentNo,
        String nickname,
        String realName,
        String college,
        String major,
        String avatarUrl,
        String qq,
        String signature,
        Boolean showCollegeMajor,
        Boolean showActivity,
        List<String> roles,
        List<String> permissions) {
}
