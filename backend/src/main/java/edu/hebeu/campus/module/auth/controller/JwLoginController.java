package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.JwLoginRequest;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.auth.dto.MailCodeSentResponse;
import edu.hebeu.campus.module.auth.dto.QqMailCodeRequest;
import edu.hebeu.campus.module.auth.dto.QqMailLoginRequest;
import edu.hebeu.campus.module.auth.service.JwLoginService;
import edu.hebeu.campus.module.auth.service.QqMailCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录入口：正方教务账号密码登录（首次登录自动建号并绑定教务）、
 * 以及已绑定 QQ 号的 QQ 邮箱验证码登录。
 */
@Tag(name = "认证-教务与QQ邮箱登录")
@RestController
@RequestMapping("/api/v1/auth/sso")
public class JwLoginController {

    private final JwLoginService jwLoginService;
    private final QqMailCodeService qqMailCodeService;

    public JwLoginController(JwLoginService jwLoginService, QqMailCodeService qqMailCodeService) {
        this.jwLoginService = jwLoginService;
        this.qqMailCodeService = qqMailCodeService;
    }

    @Operation(summary = "正方教务账号登录", description = "使用正方 V9 教务账号密码登录；教务登录成功即视为本平台登录成功，返回一次性登录码")
    @PostMapping("/jw-login")
    public Result<LoginCodeResponse> jwLogin(@Valid @RequestBody JwLoginRequest request) {
        return Result.ok(jwLoginService.login(request.username(), request.password()));
    }

    @Operation(summary = "发送 QQ 邮箱登录验证码", description = "向已绑定 QQ 号对应的 QQ 邮箱（QQ号@qq.com）发送 6 位登录验证码")
    @PostMapping("/qq-mail/send-code")
    public Result<MailCodeSentResponse> sendQqMailCode(@Valid @RequestBody QqMailCodeRequest request) {
        return Result.ok(qqMailCodeService.sendLoginCode(request.qq()));
    }

    @Operation(summary = "QQ 邮箱验证码登录", description = "校验 QQ 邮箱验证码，通过后返回一次性登录码")
    @PostMapping("/qq-mail/login")
    public Result<LoginCodeResponse> qqMailLogin(@Valid @RequestBody QqMailLoginRequest request) {
        return Result.ok(qqMailCodeService.login(request.qq(), request.code()));
    }
}
