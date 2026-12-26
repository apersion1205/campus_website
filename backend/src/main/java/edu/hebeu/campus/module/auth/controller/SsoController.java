package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.config.SsoProperties;
import edu.hebeu.campus.module.auth.sso.SsoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * 统一身份认证入口与回调（真实 CAS 协议流程）：
 * GET /api/v1/auth/sso/login?redirect=/xxx → 302 认证服务器；
 * GET /api/v1/auth/sso/callback?state=...&ticket=ST-... → 校验后 302 前端 /auth/callback?code=...。
 * 模拟模式（campus.sso.mode=mock）下 /login 会跳回前端登录页的模拟登录入口。
 */
@Tag(name = "认证-统一身份认证")
@RestController
@RequestMapping("/api/v1/auth/sso")
public class SsoController {

    private static final String CALLBACK_PATH = "/api/v1/auth/sso/callback";

    private final SsoService ssoService;
    private final SsoProperties properties;

    public SsoController(SsoService ssoService, SsoProperties properties) {
        this.ssoService = ssoService;
        this.properties = properties;
    }

    @Operation(summary = "统一身份认证登录入口（302 跳转认证服务器）")
    @GetMapping("/login")
    public ResponseEntity<Void> login(@RequestParam(required = false) String redirect, HttpServletRequest request) {
        if (!properties.isCasMode()) {
            return redirectTo(properties.frontendLoginUrlOrDefault() + "?mock=1");
        }
        return redirectTo(ssoService.startLogin(redirect, callbackBase(request)));
    }

    @Operation(summary = "统一身份认证回调（校验 state 与 ticket，换取一次性登录码后 302 前端 /auth/callback）")
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String state,
                                         @RequestParam(required = false) String ticket,
                                         HttpServletRequest request) {
        return redirectTo(ssoService.handleCallback(state, ticket, callbackBase(request)));
    }

    private String callbackBase(HttpServletRequest request) {
        if (properties.callbackUrl() != null && !properties.callbackUrl().isBlank()) {
            return properties.callbackUrl().trim();
        }
        return ServletUriComponentsBuilder.fromContextPath(request).path(CALLBACK_PATH).build().toUriString();
    }

    private ResponseEntity<Void> redirectTo(String url) {
        return ResponseEntity.status(302).location(URI.create(url)).build();
    }
}
