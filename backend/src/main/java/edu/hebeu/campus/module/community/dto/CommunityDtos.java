package edu.hebeu.campus.module.community.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 树洞社区的请求/响应 DTO 集合。
 */
public final class CommunityDtos {

    private CommunityDtos() {
    }

    /** 前台匿名视图：不包含任何真实身份字段 */
    public record HolePostView(Long id, String anonAlias, String content, List<String> images, int likeCount,
                               int commentCount, boolean liked, boolean mine, String status, boolean sensitiveHit,
                               LocalDateTime createdAt) {
    }

    public record HoleCommentView(Long id, Long postId, String anonAlias, String content, Long parentId,
                                  String replyToAlias, String status, boolean mine, LocalDateTime createdAt) {
    }

    public record HoleDetailView(HolePostView post, List<HoleCommentView> comments) {
    }

    public record HoleCommentRequest(
            @NotBlank(message = "评论内容不能为空") @Size(max = 1000, message = "评论不超过 1000 字") String content,
            Long parentId) {
    }

    public record HoleLikeResult(boolean liked, int likeCount) {
    }

    /** 后台视图：包含真实作者信息用于违规追溯 */
    public record AdminHolePostView(Long id, Long authorId, String authorNickname, String authorStudentNo,
                                    String anonAlias, String content, List<String> images, int likeCount,
                                    int commentCount, String status, boolean sensitiveHit, LocalDateTime createdAt) {
    }

    public record AdminHoleCommentView(Long id, Long postId, Long authorId, String authorNickname,
                                       String authorStudentNo, String anonAlias, String content, Long parentId,
                                       String status, boolean sensitiveHit, LocalDateTime createdAt) {
    }

    public record MuteRequest(
            @NotNull(message = "禁言时长不能为空") @Min(value = 1, message = "禁言时长至少 1 分钟")
            @Max(value = 43200, message = "单次禁言最长 30 天") Integer minutes) {
    }

    public record MuteResult(Long userId, LocalDateTime mutedUntil) {
    }
}
