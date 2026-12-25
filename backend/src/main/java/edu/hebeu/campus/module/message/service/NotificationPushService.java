package edu.hebeu.campus.module.message.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * WebSocket 推送封装：私信推送到接收者的 /user/queue/notify，公告广播到 /topic/announcement。
 * 推送失败仅记录日志，不影响业务写入。
 */
@Service
public class NotificationPushService {

    private static final Logger log = LoggerFactory.getLogger(NotificationPushService.class);

    private final SimpMessagingTemplate messagingTemplate;

    public NotificationPushService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void pushToUser(Long userId, Object payload) {
        try {
            messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/notify", payload);
        } catch (Exception ex) {
            log.warn("WebSocket 私信推送失败 userId={}: {}", userId, ex.getMessage());
        }
    }

    public void broadcastAnnouncement(Object payload) {
        try {
            messagingTemplate.convertAndSend("/topic/announcement", payload);
        } catch (Exception ex) {
            log.warn("WebSocket 公告广播失败: {}", ex.getMessage());
        }
    }
}
