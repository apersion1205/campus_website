package edu.hebeu.campus.module.library.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public final class ExtrasDtos {

    private ExtrasDtos() {
    }

    public record PlatformRequest(
            @NotBlank(message = "平台名称不能为空") @Size(max = 64) String name,
            @Size(max = 500) String description,
            @NotBlank(message = "访问链接不能为空") @Pattern(regexp = "^https?://.+", message = "链接必须以 http:// 或 https:// 开头") @Size(max = 512) String url,
            @Size(max = 512) String iconUrl) {
    }

    public record NoticeRequest(
            @NotBlank(message = "标题不能为空") @Size(max = 255) String title,
            @NotBlank(message = "来源分类不能为空") @Pattern(regexp = "SCHOOL|COLLEGE|JWC|OTHER", message = "来源分类不合法") String category,
            LocalDate publishTime,
            @Size(max = 200000) String contentHtml,
            @Size(max = 5000) String attachments) {
    }

    public record NoticeSourceRequest(
            @NotBlank(message = "来源名称不能为空") @Size(max = 64) String name,
            @NotBlank(message = "来源分类不能为空") @Pattern(regexp = "SCHOOL|COLLEGE|JWC|OTHER", message = "来源分类不合法") String category,
            @NotBlank(message = "列表页地址不能为空") @Pattern(regexp = "^https?://.+", message = "链接必须以 http:// 或 https:// 开头") @Size(max = 512) String listUrl,
            Boolean enabled) {
    }
}
