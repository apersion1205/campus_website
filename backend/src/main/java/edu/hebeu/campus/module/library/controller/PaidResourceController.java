package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CredentialBindRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CredentialStatus;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidAccessView;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceView;
import edu.hebeu.campus.module.library.service.PaidResourceService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "公共-正版/付费资源")
@RestController
@RequestMapping("/api/v1")
public class PaidResourceController {

    private final PaidResourceService paidResourceService;

    public PaidResourceController(PaidResourceService paidResourceService) {
        this.paidResourceService = paidResourceService;
    }

    @Operation(summary = "正版/付费软件资源目录（官方入口）")
    @GetMapping("/public/paid-resources")
    public Result<List<PaidResourceView>> publicList() {
        return Result.ok(paidResourceService.listPublic());
    }

    @Operation(summary = "查询本人对该资源的个人凭证绑定状态")
    @GetMapping("/paid-resources/{id}/credential")
    public Result<CredentialStatus> credentialStatus(@AuthenticationPrincipal LoginUser principal,
                                                     @PathVariable Long id) {
        return Result.ok(paidResourceService.credentialStatus(principal.id(), id));
    }

    @Operation(summary = "绑定本人已购账号的个人令牌/授权码（调用官方接口校验，AES-GCM 加密存储，不保存密码）")
    @PostMapping("/paid-resources/{id}/credential")
    public Result<CredentialStatus> bindCredential(@AuthenticationPrincipal LoginUser principal,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody CredentialBindRequest request) {
        return Result.ok(paidResourceService.bindCredential(principal.id(), id, request.credential()));
    }

    @Operation(summary = "解绑个人凭证")
    @DeleteMapping("/paid-resources/{id}/credential")
    public Result<Void> unbindCredential(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        paidResourceService.unbindCredential(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "获取官方下载入口（PERSONAL_TOKEN 类型需先绑定并通过官方校验）")
    @PostMapping("/paid-resources/{id}/access")
    public Result<PaidAccessView> access(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        return Result.ok(paidResourceService.access(principal.id(), id));
    }
}
