package edu.hebeu.campus.module.library.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 开源资源抓取来源与正版/付费资源相关 DTO。
 */
public final class ResourceDtos {

    private ResourceDtos() {
    }

    public record ResourceSourceRequest(
            @NotBlank(message = "来源名称不能为空") @Size(max = 64) String name,
            @NotBlank(message = "来源类型不能为空")
            @Pattern(regexp = "GITHUB_REPO|GITHUB_SEARCH|URL", message = "来源类型不合法") String sourceType,
            @NotBlank(message = "来源目标不能为空") @Size(max = 512) String target,
            @Size(max = 64) String license,
            Boolean enabled,
            Boolean autoApprove,
            @Min(value = 1, message = "单次同步条数至少为 1") @Max(value = 50, message = "单次同步条数最多为 50") Integer maxItems) {
    }

    public record ResourceSourceView(Long id, String name, String sourceType, String target, String license,
                                     Integer enabled, Integer autoApprove, Integer maxItems,
                                     LocalDateTime lastSyncAt, String lastResult,
                                     LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record CrawlResult(int sources, int created, int skipped, int failed, List<String> details) {
    }

    // ---------- 正版/付费资源 ----------

    public record PaidResourceRequest(
            @NotBlank(message = "名称不能为空") @Size(max = 128) String name,
            @Size(max = 128) String vendor,
            @Size(max = 1000) String description,
            @NotBlank(message = "官方链接不能为空") @Size(max = 512) String officialUrl,
            @Pattern(regexp = "LINK_ONLY|PERSONAL_TOKEN", message = "凭证类型不合法") String credentialType,
            @Size(max = 512) String verifyUrl,
            Boolean requiresAccount,
            @Min(value = 0, message = "排序不能为负数") Integer sortOrder,
            @Pattern(regexp = "APPROVED|HIDDEN", message = "状态不合法") String status) {
    }

    public record PaidResourceView(Long id, String name, String vendor, String description, String officialUrl,
                                   String credentialType, String verifyUrl, Boolean requiresAccount,
                                   Integer sortOrder, String status) {
    }

    public record CredentialBindRequest(
            @NotBlank(message = "授权凭证不能为空") @Size(max = 4096, message = "授权凭证过长") String credential) {
    }

    public record CredentialStatus(Long resourceId, boolean linkOnly, boolean bound, boolean verified,
                                   String hint, LocalDateTime verifiedAt) {
    }

    public record PaidAccessView(Long resourceId, String name, String downloadUrl, String credentialType,
                                 boolean verified, String message) {
    }
}
