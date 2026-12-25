package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.MockLoginRequest;
import edu.hebeu.campus.module.auth.dto.MockLoginResponse;
import edu.hebeu.campus.module.auth.service.LoginCodeStore;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开发/演示环境模拟 SSO 登录：仅在 campus.sso.mock-enabled=true（默认 dev 开启、prod 关闭）时注册。
 * 流程与真实统一身份认证一致：按学号建号/取号 → 生成一次性登录码（60 秒）→ 前端用其换令牌。
 */
@Tag(name = "认证-开发模拟登录")
@RestController
@RequestMapping("/api/v1/auth/sso")
@ConditionalOnProperty(prefix = "campus.sso", name = "mock-enabled", havingValue = "true")
public class MockSsoController {

    private final UserAccountService accountService;
    private final LoginCodeStore loginCodeStore;

    public MockSsoController(UserAccountService accountService, LoginCodeStore loginCodeStore) {
        this.accountService = accountService;
        this.loginCodeStore = loginCodeStore;
    }

    @Operation(summary = "模拟统一身份认证登录（仅开发/演示环境）", description = "按学号自动建号并返回一次性登录码")
    @PostMapping("/mock-login")
    public Result<MockLoginResponse> mockLogin(@Valid @RequestBody MockLoginRequest request) {
        SysUser user = accountService.findOrCreateFromSso(request.studentNo().trim(), request.realName(), null, null);
        String code = loginCodeStore.create(user.getId());
        return Result.ok(new MockLoginResponse(code));
    }
}
