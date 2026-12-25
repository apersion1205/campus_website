package edu.hebeu.campus.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理后台（仪表盘、用户管理、操作日志）的请求/响应 DTO。
 */
public final class AdminDtos {

    private AdminDtos() {
    }

    /** 后台仪表盘统计 */
    public record DashboardStats(long userCount, long todayNewUsers, long pendingMaterials, long pendingComments,
                                 long pendingCompetitionApplications, long pendingNotices, long pendingPlatforms,
                                 long pendingFeedback, long pendingHoles, long pendingHoleComments,
                                 long totalMaterials, long totalHoles, long totalNotices, long totalFeedback) {
    }

    /** 后台用户列表视图 */
    public record AdminUserView(Long id, String studentNo, String nickname, String realName, String college,
                                String major, String status, LocalDateTime mutedUntil, LocalDateTime lastLoginAt,
                                LocalDateTime createdAt, List<String> roles) {
    }

    public record UpdateStatusRequest(
            @NotBlank(message = "状态不能为空") @Pattern(regexp = "ACTIVE|DISABLED", message = "状态只能是 ACTIVE 或 DISABLED") String status) {
    }

    public record UpdateRolesRequest(
            @NotEmpty(message = "至少选择一个角色") List<@NotBlank String> roles) {
    }

    public record ResetNicknameRequest(
            @NotBlank(message = "昵称不能为空") @Size(max = 64, message = "昵称不超过 64 字") String nickname) {
    }

    /** 操作日志视图 */
    public record OperationLogView(Long id, Long operatorId, String operatorName, String action, String targetType,
                                   String targetId, String detail, String ip, LocalDateTime createdAt) {
    }
}
