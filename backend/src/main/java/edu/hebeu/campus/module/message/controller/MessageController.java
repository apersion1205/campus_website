package edu.hebeu.campus.module.message.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.storage.FileStorageService;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementView;
import edu.hebeu.campus.module.message.dto.MessageDtos.ConversationView;
import edu.hebeu.campus.module.message.dto.MessageDtos.MessageView;
import edu.hebeu.campus.module.message.dto.MessageDtos.UnreadSummary;
import edu.hebeu.campus.module.message.dto.MessageDtos.UserBrief;
import edu.hebeu.campus.module.message.service.AnnouncementService;
import edu.hebeu.campus.module.message.service.MessageService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Tag(name = "站内信与公告（用户）")
@RestController
@RequestMapping("/api/v1")
public class MessageController {

    private final MessageService messageService;
    private final AnnouncementService announcementService;
    private final FileStorageService fileStorageService;

    public MessageController(MessageService messageService,
                             AnnouncementService announcementService,
                             FileStorageService fileStorageService) {
        this.messageService = messageService;
        this.announcementService = announcementService;
        this.fileStorageService = fileStorageService;
    }

    // ---------- 用户联想 ----------

    @Operation(summary = "按学号或昵称模糊联想用户（学号脱敏）")
    @GetMapping("/users/search")
    public Result<List<UserBrief>> searchUsers(@AuthenticationPrincipal LoginUser principal,
                                               @RequestParam String keyword) {
        return Result.ok(messageService.searchUsers(principal.id(), keyword));
    }

    // ---------- 私信 ----------

    @Operation(summary = "发送私信（multipart：receiverId、content、files）")
    @PostMapping(value = "/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<MessageView> send(@AuthenticationPrincipal LoginUser principal,
                                    @RequestParam Long receiverId,
                                    @RequestParam(required = false) String content,
                                    @RequestParam(value = "files", required = false) List<MultipartFile> files) {
        return Result.ok(messageService.send(principal.id(), receiverId, content, files));
    }

    @Operation(summary = "我的会话列表（含未读数）")
    @GetMapping("/messages/conversations")
    public Result<List<ConversationView>> conversations(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(messageService.conversations(principal.id()));
    }

    @Operation(summary = "会话消息（按时间正序返回，同时标记对方发来的消息为已读）")
    @GetMapping("/messages/conversations/{id}/messages")
    public Result<PageResult<MessageView>> messages(@AuthenticationPrincipal LoginUser principal,
                                                    @PathVariable Long id,
                                                    @RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "50") long size) {
        return Result.ok(messageService.messages(principal.id(), id, page, size));
    }

    @Operation(summary = "标记会话已读")
    @PostMapping("/messages/conversations/{id}/read")
    public Result<Void> markRead(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        messageService.markRead(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "删除（对自己隐藏）会话")
    @DeleteMapping("/messages/conversations/{id}")
    public Result<Void> hide(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        messageService.hide(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "未读数汇总（私信 + 公告）")
    @GetMapping("/messages/unread")
    public Result<UnreadSummary> unread(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(messageService.unreadSummary(principal.id()));
    }

    @Operation(summary = "私信附件下载（仅会话双方可下载）")
    @GetMapping("/messages/files/{fileId}/download")
    public ResponseEntity<StreamingResponseBody> download(@AuthenticationPrincipal LoginUser principal,
                                                          @PathVariable Long fileId) {
        FileObject file = messageService.requireMessageFile(principal.id(), fileId);
        InputStream inputStream = fileStorageService.download(file.getObjectKey());
        String encodedName = URLEncoder.encode(file.getOriginalName(), StandardCharsets.UTF_8).replace("+", "%20");
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (file.getMime() != null && !file.getMime().isBlank()) {
            try {
                mediaType = MediaType.parseMediaType(file.getMime());
            } catch (Exception ignored) {
                // 非法 MIME 回退为二进制流
            }
        }
        StreamingResponseBody body = out -> {
            try (InputStream in = inputStream) {
                in.transferTo(out);
            }
        };
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                .header("X-Content-Type-Options", "nosniff");
        if (file.getSize() != null && file.getSize() > 0) {
            builder.contentLength(file.getSize());
        }
        return builder.body(body);
    }

    // ---------- 系统公告 ----------

    @Operation(summary = "系统公告列表（含已读状态）")
    @GetMapping("/announcements")
    public Result<PageResult<AnnouncementView>> announcements(@AuthenticationPrincipal LoginUser principal,
                                                              @RequestParam(defaultValue = "1") long page,
                                                              @RequestParam(defaultValue = "10") long size) {
        return Result.ok(announcementService.pageForUser(principal.id(), page, size));
    }

    @Operation(summary = "公告详情（查看即标记已读）")
    @GetMapping("/announcements/{id}")
    public Result<AnnouncementView> announcementDetail(@AuthenticationPrincipal LoginUser principal,
                                                       @PathVariable Long id) {
        return Result.ok(announcementService.detailForUser(principal.id(), id));
    }

    @Operation(summary = "标记公告已读")
    @PostMapping("/announcements/{id}/read")
    public Result<Void> readAnnouncement(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        announcementService.markRead(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "未读公告数")
    @GetMapping("/announcements/unread-count")
    public Result<Map<String, Long>> announcementUnreadCount(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(Map.of("count", announcementService.unreadCount(principal.id())));
    }

    @Operation(summary = "当前用户未读的重要公告（登录后强制弹窗提醒）")
    @GetMapping("/announcements/important-unread")
    public Result<List<AnnouncementView>> importantUnreadAnnouncements(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(announcementService.importantUnread(principal.id()));
    }
}
