package edu.hebeu.campus.module.auth.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户公开主页 DTO：仅包含可公开展示的信息，不返回学号、真实姓名、QQ 号等隐私字段。
 */
public final class PublicProfileDtos {

    private PublicProfileDtos() {
    }

    public record PublicMaterialView(Long id, String title, String category, String courseName,
                                     BigDecimal ratingAvg, Integer likeCount, Integer commentCount,
                                     LocalDateTime updatedAt) {
    }

    public record PublicCommentView(Long commentId, Long materialId, String materialTitle, String content,
                                    LocalDateTime createdAt) {
    }

    public record PublicProfileView(Long id, String nickname, String avatarUrl, String signature,
                                    String college, String major, LocalDateTime createdAt,
                                    long materialCount, long commentCount, long receivedLikes,
                                    List<PublicMaterialView> materials, List<PublicCommentView> comments) {
    }
}
