package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.JwLoginRequest;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.auth.service.JwLoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 正方教务账号登录入口：仅当 campus.jw.mode=zf（真实正方 V9 对接）时可用。
 * 以正方教务系统能否登录作为本平台的登录依据，登录成功后同时建立教务会话。
 */
@Tag(name = "认证-正方教务登录")
@RestController
@RequestMapping("/api/v1/auth/sso")
public class JwLoginController {

    private final JwLoginService jwLoginService;

    public JwLoginController(JwLoginService jwLoginService) {
        this.jwLoginService = jwLoginService;
    }

    @Operation(summary = "正方教务账号登录", description = "使用正方 V9 教务账号密码登录；教务登录成功即视为本平台登录成功，返回一次性登录码")
    @PostMapping("/jw-login")
    public Result<LoginCodeResponse> jwLogin(@Valid @RequestBody JwLoginRequest request) {
        return Result.ok(jwLoginService.login(request.username(), request.password()));
    }
}
