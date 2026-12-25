package edu.hebeu.campus.module.system.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.system.dto.AdminDtos.OperationLogView;
import edu.hebeu.campus.module.system.service.OperationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理后台-操作日志")
@RestController
@RequestMapping("/api/v1/admin/operation-logs")
public class AdminOperationLogController {

    private final OperationLogService operationLogService;

    public AdminOperationLogController(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @PreAuthorize("hasAuthority('operation-log:view')")
    @Operation(summary = "后台操作日志（按时间倒序分页）")
    @GetMapping
    public Result<PageResult<OperationLogView>> list(@RequestParam(required = false) Long operatorId,
                                                     @RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "20") long size) {
        return Result.ok(operationLogService.list(operatorId, page, size));
    }
}
