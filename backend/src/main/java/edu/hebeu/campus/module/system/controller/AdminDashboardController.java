package edu.hebeu.campus.module.system.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.system.dto.AdminDtos.DashboardStats;
import edu.hebeu.campus.module.system.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理后台-仪表盘")
@RestController
@RequestMapping("/api/v1/admin/dashboard")
public class AdminDashboardController {

    private final DashboardService dashboardService;

    public AdminDashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @PreAuthorize("hasAuthority('dashboard:view')")
    @Operation(summary = "仪表盘统计（待审核数量、总量与今日新增用户）")
    @GetMapping
    public Result<DashboardStats> stats() {
        return Result.ok(dashboardService.stats());
    }
}
