package edu.hebeu.campus.module.library.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 课程资料库模块的请求/响应 DTO 集合。
 */
public final class LibraryDtos {

    private LibraryDtos() {
    }

    // ---------- 课程 ----------

    public record CourseRequest(
            @NotBlank(message = "课程名称不能为空") @Size(max = 128) String name,
            @Size(max = 64) String teacher,
            @NotNull(message = "开课年份不能为空") @Min(value = 2000, message = "年份不合法") @Max(value = 2100, message = "年份不合法") Integer year,
            @Size(max = 1000) String description,
            @Pattern(regexp = "ACTIVE|HIDDEN", message = "状态只能是 ACTIVE 或 HIDDEN") String status) {
    }

    public record TextbookImage(Long fileId, String name) {
    }

    public record CourseView(Long id, String name, String teacher, Integer year, String description,
                             String status, long materialCount, List<TextbookImage> textbookImages) {
    }

    public record CourseDetail(CourseView course, List<MaterialSummary> materials) {
    }

    // ---------- 资料 ----------

    public record AttachmentView(Long fileId, String fileName, Long size, String mime) {
    }

    public record MaterialSummary(Long id, String title, String category, Long courseId, String courseName,
                                  Long uploaderId, String uploaderNickname, String status, String reviewRemark,
                                  BigDecimal ratingAvg, Integer ratingCount, Integer commentCount,
                                  Integer attachmentCount, Integer viewCount,
                                  String origin, String sourceUrl, String sourceName, String license,
                                  LocalDateTime createdAt, LocalDateTime updatedAt, Integer likeCount) {
    }

    public record CommentView(Long id, Long userId, String nickname, String avatarUrl, Long parentId,
                              Long replyToUserId, String replyToNickname, String content,
                              String status, Integer sensitiveHit, Integer likeCount, Boolean liked, Boolean mine,
                              LocalDateTime createdAt) {
    }

    public record MaterialDetail(Long id, String title, String contentMd, String category, Long courseId,
                                 String courseName, Long uploaderId, String uploaderNickname, String status,
                                 BigDecimal ratingAvg, Integer ratingCount, Integer commentCount, Integer viewCount,
                                 Integer myRating, List<AttachmentView> attachments, List<CommentView> comments,
                                 String origin, String sourceUrl, String sourceName, String license,
                                 LocalDateTime createdAt, LocalDateTime updatedAt, Integer likeCount, Boolean liked) {
    }

    public record RatingResult(Integer myRating, BigDecimal ratingAvg, Integer ratingCount) {
    }

    public record LikeResult(boolean liked, long likeCount) {
    }

    public record RatingRequest(
            @NotNull(message = "评分不能为空") @Min(value = 1, message = "评分为 1-5 星") @Max(value = 5, message = "评分为 1-5 星") Integer score) {
    }

    public record CommentRequest(
            @NotBlank(message = "评论内容不能为空") @Size(max = 1000, message = "评论最多 1000 字") String content,
            Long parentId) {
    }

    public record MaterialUpdateRequest(
            @NotBlank(message = "标题不能为空") @Size(max = 128) String title,
            @Size(max = 50000) String contentMd) {
    }

    // ---------- 反馈 ----------

    public record FeedbackRequest(
            @NotBlank(message = "类型不能为空") @Pattern(regexp = "BUG|SUGGESTION|REPORT|OTHER", message = "类型不合法") String type,
            @NotBlank(message = "标题不能为空") @Size(max = 128) String title,
            @NotBlank(message = "内容不能为空") @Size(max = 5000) String content,
            @Pattern(regexp = "^$|MATERIAL|COMMENT|POST|PLATFORM", message = "举报对象类型不合法") String targetType,
            Long targetId,
            @Size(max = 64) String contact) {
    }

    public record FeedbackView(Long id, Long userId, String submitterNickname, String type, String title, String content,
                               String targetType, Long targetId, String contact, String status, String adminReply,
                               LocalDateTime handledAt, LocalDateTime createdAt) {
    }

    public record FeedbackHandleRequest(
            @NotBlank(message = "状态不能为空") @Pattern(regexp = "PROCESSING|RESOLVED|REJECTED|CLOSED", message = "状态不合法") String status,
            @Size(max = 5000) String reply) {
    }

    public record SensitiveWordRequest(
            @NotBlank(message = "敏感词不能为空") @Size(max = 64) String word,
            @Size(max = 32) String category,
            Boolean enabled) {
    }

    public record ReviewRemarkRequest(@Size(max = 255) String remark) {
    }
}
