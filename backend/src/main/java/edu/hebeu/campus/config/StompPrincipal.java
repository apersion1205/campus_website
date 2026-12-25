package edu.hebeu.campus.config;

import java.security.Principal;

/**
 * WebSocket STOMP 会话主体：name 为用户 ID 字符串，用于 /user/queue/** 用户目的地路由。
 */
public record StompPrincipal(String name) implements Principal {

    @Override
    public String getName() {
        return name;
    }
}
