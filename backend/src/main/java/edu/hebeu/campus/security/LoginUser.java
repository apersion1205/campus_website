package edu.hebeu.campus.security;

import java.util.List;

/**
 * 认证通过后放入 SecurityContext 的当前登录用户信息。
 */
public record LoginUser(Long id, List<String> roles, List<String> permissions) {
}
