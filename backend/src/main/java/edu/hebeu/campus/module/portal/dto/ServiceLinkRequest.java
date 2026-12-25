package edu.hebeu.campus.module.portal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ServiceLinkRequest(
        @NotBlank(message = "名称不能为空") @Size(max = 64) String name,
        @Size(max = 255) String description,
        @NotBlank(message = "链接不能为空") @Pattern(regexp = "^https?://.+", message = "链接必须以 http:// 或 https:// 开头") @Size(max = 512) String url,
        @Size(max = 512) String iconUrl,
        @NotBlank(message = "分类不能为空") @Pattern(regexp = "CAMPUS|TOOL|DEV", message = "分类只能是 CAMPUS/TOOL/DEV") String category,
        Integer sortOrder,
        Boolean enabled) {
}
