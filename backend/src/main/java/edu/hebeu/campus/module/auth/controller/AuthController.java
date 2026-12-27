package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.LoginCodeRequest;
import edu.hebeu.campus.module.auth.dto.RefreshTokenRequest;
import edu.hebeu.campus.module.auth.dto.TokenResponse;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.auth.service.AuthService;
import edu.hebeu.campus.module.auth.service.JwLoginService;
import edu.hebeu.campus.module.auth.service.QqMailCodeService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;
    private final JwLoginService jwLoginService;
    private final QqMailCodeService qqMailCodeService;

    public AuthController(AuthService authService, JwLoginService jwLoginService,
                          QqMailCodeService qqMailCodeService) {
        this.authService = authService;
        this.jwLoginService = jwLoginService;
        this.qqMailCodeService = qqMailCodeService;
    }

    @Operation(summary = "认证方式配置", description = "告知前端当前启用正方教务登录与 QQ 邮箱验证码登录")
    @GetMapping("/sso/config")
    public Result<java.util.Map<String, Object>> ssoConfig() {
        return Result.ok(java.util.Map.of(
                "jwLoginEnabled", jwLoginService.isEnabled(),
                "qqMailLoginEnabled", qqMailCodeService.isEnabled()));
    }

    @Operation(summary = "一次性登录码换取令牌", description = "统一身份认证回调成功后，前端使用临时登录码换取 Access/Refresh Token")
    @PostMapping("/token")
    public Result<TokenResponse> token(@Valid @RequestBody LoginCodeRequest request) {
        return Result.ok(authService.redeemLoginCode(request.code()));
    }

    @Operation(summary = "刷新令牌", description = "使用 Refresh Token 换取新的令牌对，旧 Refresh Token 随即失效")
    @PostMapping("/refresh")
    public Result<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return Result.ok(authService.refresh(request.refreshToken()));
    }

    @Operation(summary = "退出登录", description = "吊销当前 Access Token 与 Refresh Token")
    @PostMapping("/logout")
    public Result<Void> logout(@AuthenticationPrincipal LoginUser principal,
                               @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        String accessToken = null;
        if (authorization != null && authorization.startsWith(BEARER_PREFIX)) {
            accessToken = authorization.substring(BEARER_PREFIX.length()).trim();
        }
        authService.logout(principal, accessToken);
        return Result.ok();
    }

    @Operation(summary = "当前登录用户信息")
    @GetMapping("/me")
    public Result<UserMeResponse> me(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(authService.me(principal.id()));
    }
}
