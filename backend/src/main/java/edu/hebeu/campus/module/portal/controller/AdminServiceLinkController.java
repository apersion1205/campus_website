package edu.hebeu.campus.module.portal.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.portal.dto.ServiceLinkRequest;
import edu.hebeu.campus.module.portal.entity.ServiceLink;
import edu.hebeu.campus.module.portal.service.ServiceLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理-服务入口")
@RestController
@RequestMapping("/api/v1/admin/services")
@PreAuthorize("hasAuthority('service:manage')")
public class AdminServiceLinkController {

    private final ServiceLinkService serviceLinkService;

    public AdminServiceLinkController(ServiceLinkService serviceLinkService) {
        this.serviceLinkService = serviceLinkService;
    }

    @Operation(summary = "全部服务入口（含停用）")
    @GetMapping
    public Result<List<ServiceLink>> list() {
        return Result.ok(serviceLinkService.listAll());
    }

    @Operation(summary = "新增服务入口")
    @PostMapping
    public Result<ServiceLink> create(@Valid @RequestBody ServiceLinkRequest request) {
        return Result.ok(serviceLinkService.create(request));
    }

    @Operation(summary = "修改服务入口")
    @PutMapping("/{id}")
    public Result<ServiceLink> update(@PathVariable Long id, @Valid @RequestBody ServiceLinkRequest request) {
        return Result.ok(serviceLinkService.update(id, request));
    }

    @Operation(summary = "删除服务入口")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        serviceLinkService.delete(id);
        return Result.ok();
    }
}
