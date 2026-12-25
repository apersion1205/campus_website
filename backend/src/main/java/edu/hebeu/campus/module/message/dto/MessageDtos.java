package edu.hebeu.campus.module.message.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内信与公告模块的请求/响应 DTO 集合。
 */
public final class MessageDtos {

    private MessageDtos() {
    }

    /** 用户联想结果（学号脱敏展示） */
    public record UserBrief(Long id, String nickname, String studentNoMasked) {
    }

    public record MessageAttachmentView(Long fileId, String fileName, Long size, String mime, boolean image) {
    }

    public record MessageView(Long id, Long conversationId, Long senderId, Long receiverId, String content,
                              List<MessageAttachmentView> attachments, LocalDateTime readAt, LocalDateTime createdAt,
                              boolean mine) {
    }

    public record ConversationView(Long id, Long peerId, String peerNickname, String lastMessagePreview,
                                   LocalDateTime lastMessageAt, long unreadCount) {
    }

    public record UnreadSummary(long messageUnread, long announcementUnread, long total) {
    }

    public record AnnouncementRequest(
            @NotBlank(message = "公告标题不能为空") @Size(max = 128, message = "公告标题不超过 128 字") String title,
            @NotBlank(message = "公告正文不能为空") @Size(max = 10000, message = "公告正文不超过 10000 字") String content) {
    }

    public record AnnouncementView(Long id, String title, String content, Long senderId, String senderNickname,
                                   boolean read, Long readCount, Long totalUsers, LocalDateTime createdAt) {
    }

    /** WebSocket 私信推送负载（/user/queue/notify） */
    public record NotifyMessage(String type, Long conversationId, Long messageId, Long senderId,
                                String senderNickname, String preview, long unreadCount, long announcementUnread) {
        public static final String TYPE = "MESSAGE";
    }

    /** WebSocket 公告广播负载（/topic/announcement） */
    public record NotifyAnnouncement(String type, Long id, String title) {
        public static final String TYPE = "ANNOUNCEMENT";
    }
}
