package edu.hebeu.campus.module.system.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.system.dto.AdminDtos.AdminUserView;
import edu.hebeu.campus.module.system.dto.AdminDtos.ResetNicknameRequest;
import edu.hebeu.campus.module.system.dto.AdminDtos.UpdateRolesRequest;
import edu.hebeu.campus.module.system.dto.AdminDtos.UpdateStatusRequest;
import edu.hebeu.campus.module.system.service.AdminUserService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理后台-用户管理")
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "用户列表（按学号/昵称/姓名搜索，按状态筛选）")
    @GetMapping
    public Result<PageResult<AdminUserView>> list(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size) {
        return Result.ok(adminUserService.list(keyword, status, page, size));
    }

    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "启用/禁用用户（禁用后已签发令牌立即失效）")
    @PutMapping("/{id}/status")
    public Result<AdminUserView> updateStatus(@AuthenticationPrincipal LoginUser principal,
                                              @PathVariable Long id,
                                              @Valid @RequestBody UpdateStatusRequest request) {
        return Result.ok(adminUserService.updateStatus(principal.id(), id, request.status()));
    }

    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "分配角色（USER / COMPETITION_ADMIN / ADMIN）")
    @PutMapping("/{id}/roles")
    public Result<AdminUserView> updateRoles(@AuthenticationPrincipal LoginUser principal,
                                             @PathVariable Long id,
                                             @Valid @RequestBody UpdateRolesRequest request) {
        return Result.ok(adminUserService.updateRoles(principal.id(), id, request.roles()));
    }

    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "重置用户昵称")
    @PutMapping("/{id}/nickname")
    public Result<AdminUserView> resetNickname(@PathVariable Long id,
                                               @Valid @RequestBody ResetNicknameRequest request) {
        return Result.ok(adminUserService.resetNickname(id, request.nickname()));
    }
}
