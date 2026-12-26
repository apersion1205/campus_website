package edu.hebeu.campus.module.auth.sso;

/**
 * 统一身份认证返回的身份信息（最小化采集：学号、姓名、学院、专业）。
 */
public record SsoUser(String studentNo, String realName, String college, String major) {
}
