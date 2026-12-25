package edu.hebeu.campus.module.message.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.message.dto.MessageDtos.ConversationView;
import edu.hebeu.campus.module.message.dto.MessageDtos.MessageAttachmentView;
import edu.hebeu.campus.module.message.dto.MessageDtos.MessageView;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyMessage;
import edu.hebeu.campus.module.message.dto.MessageDtos.UnreadSummary;
import edu.hebeu.campus.module.message.dto.MessageDtos.UserBrief;
import edu.hebeu.campus.module.message.entity.Conversation;
import edu.hebeu.campus.module.message.entity.Message;
import edu.hebeu.campus.module.message.entity.MessageAttachment;
import edu.hebeu.campus.module.message.mapper.ConversationMapper;
import edu.hebeu.campus.module.message.mapper.MessageAttachmentMapper;
import edu.hebeu.campus.module.message.mapper.MessageMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 站内信私信：用户联想、会话（user_a_id &lt; user_b_id 唯一）、消息与附件、已读/未读、WebSocket 推送。
 */
@Service
public class MessageService {

    public static final int MAX_CONTENT_LENGTH = 2000;
    public static final int MAX_FILES = 5;
    public static final long MAX_FILE_SIZE = 20L * 1024 * 1024;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final MessageAttachmentMapper attachmentMapper;
    private final SysUserMapper userMapper;
    private final FileObjectMapper fileObjectMapper;
    private final StoredFileService storedFileService;
    private final SensitiveWordService sensitiveWordService;
    private final NotificationPushService pushService;
    private final AnnouncementService announcementService;

    public MessageService(ConversationMapper conversationMapper,
                          MessageMapper messageMapper,
                          MessageAttachmentMapper attachmentMapper,
                          SysUserMapper userMapper,
                          FileObjectMapper fileObjectMapper,
                          StoredFileService storedFileService,
                          SensitiveWordService sensitiveWordService,
                          NotificationPushService pushService,
                          AnnouncementService announcementService) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.attachmentMapper = attachmentMapper;
        this.userMapper = userMapper;
        this.fileObjectMapper = fileObjectMapper;
        this.storedFileService = storedFileService;
        this.sensitiveWordService = sensitiveWordService;
        this.pushService = pushService;
        this.announcementService = announcementService;
    }

    // ---------- 用户联想 ----------

    public List<UserBrief> searchUsers(Long currentUserId, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        String kw = keyword.trim();
        List<SysUser> users = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getStatus, "ACTIVE")
                .ne(SysUser::getId, currentUserId)
                .and(w -> w.like(SysUser::getStudentNo, kw).or().like(SysUser::getNickname, kw))
                .orderByAsc(SysUser::getId)
                .last("LIMIT 10"));
        return users.stream()
                .map(u -> new UserBrief(u.getId(), nickname(u.getNickname()), maskStudentNo(u.getStudentNo())))
                .toList();
    }

    // ---------- 发送 ----------

    @Transactional
    public MessageView send(Long senderId, Long receiverId, String content, List<MultipartFile> files) {
        SysUser receiver = receiverId == null ? null : userMapper.selectById(receiverId);
        if (receiver == null || !"ACTIVE".equals(receiver.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "接收用户不存在或已被禁用");
        }
        if (Objects.equals(senderId, receiverId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不能给自己发送消息");
        }
        List<MultipartFile> realFiles = files == null ? List.of()
                : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (realFiles.size() > MAX_FILES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "单条消息最多 " + MAX_FILES + " 个附件");
        }
        String text = content == null ? "" : content.trim();
        if (text.isEmpty() && realFiles.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "消息内容不能为空");
        }
        if (text.length() > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "消息内容不超过 " + MAX_CONTENT_LENGTH + " 字");
        }
        if (!text.isEmpty() && sensitiveWordService.contains(text)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "消息内容包含敏感词，请修改后重试");
        }
        return doSend(senderId, receiver, text, realFiles);
    }

    /** 系统通知（如反馈处理结果），复用私信会话；不提送给发送者以外的限制仍生效 */
    @Transactional
    public void sendSystemMessage(Long senderId, Long receiverId, String content) {
        if (Objects.equals(senderId, receiverId)) {
            return;
        }
        SysUser receiver = receiverId == null ? null : userMapper.selectById(receiverId);
        if (receiver == null || !"ACTIVE".equals(receiver.getStatus())) {
            return;
        }
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > MAX_CONTENT_LENGTH) {
            text = text.substring(0, MAX_CONTENT_LENGTH);
        }
        doSend(senderId, receiver, text, List.of());
    }

    private MessageView doSend(Long senderId, SysUser receiver, String text, List<MultipartFile> files) {
        Long receiverId = receiver.getId();
        Conversation conversation = getOrCreateConversation(senderId, receiverId);
        LocalDateTime now = LocalDateTime.now();

        Message message = new Message();
        message.setConversationId(conversation.getId());
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(text);
        messageMapper.insert(message);

        List<MessageAttachment> attachments = new ArrayList<>();
        int order = 0;
        for (MultipartFile file : files) {
            FileObject stored = storedFileService.store(file, senderId, "message",
                    StoredFileService.DOCUMENT_EXT, MAX_FILE_SIZE);
            MessageAttachment attachment = new MessageAttachment();
            attachment.setMessageId(message.getId());
            attachment.setFileId(stored.getId());
            attachment.setSortOrder(order++);
            attachmentMapper.insert(attachment);
            attachments.add(attachment);
        }

        conversation.setLastMessageAt(now);
        conversation.setUserAHidden(0);
        conversation.setUserBHidden(0);
        conversationMapper.updateById(conversation);

        MessageView view = toMessageViews(List.of(message), senderId).get(0);

        SysUser sender = userMapper.selectById(senderId);
        String senderNickname = nickname(sender == null ? null : sender.getNickname());
        String preview = text.isEmpty() ? "[附件]" : (text.length() > 30 ? text.substring(0, 30) + "…" : text);
        long receiverUnread = messageUnread(receiverId);
        long announcementUnread = announcementService.unreadCount(receiverId);
        pushService.pushToUser(receiverId, new NotifyMessage(NotifyMessage.TYPE, conversation.getId(), message.getId(),
                senderId, senderNickname, preview, receiverUnread, announcementUnread));
        return view;
    }

    // ---------- 会话列表 ----------

    public List<ConversationView> conversations(Long userId) {
        List<Conversation> list = conversationMapper.selectList(Wrappers.<Conversation>lambdaQuery()
                .and(w -> w.nested(n -> n.eq(Conversation::getUserAId, userId).eq(Conversation::getUserAHidden, 0))
                        .or(n -> n.eq(Conversation::getUserBId, userId).eq(Conversation::getUserBHidden, 0)))
                .orderByDesc(Conversation::getLastMessageAt)
                .orderByDesc(Conversation::getId));
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(Conversation::getId).toList();
        Set<Long> peerIds = list.stream().map(c -> peerId(c, userId)).collect(Collectors.toSet());
        Map<Long, String> nicknames = peerIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(peerIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> nickname(u.getNickname()), (a, b) -> a));

        Map<Long, Long> unreadCounts = messageMapper.selectList(Wrappers.<Message>lambdaQuery()
                        .in(Message::getConversationId, ids)
                        .eq(Message::getReceiverId, userId)
                        .isNull(Message::getReadAt))
                .stream().collect(Collectors.groupingBy(Message::getConversationId, Collectors.counting()));

        return list.stream().map(c -> {
            Long peer = peerId(c, userId);
            Message last = messageMapper.selectOne(Wrappers.<Message>lambdaQuery()
                    .eq(Message::getConversationId, c.getId())
                    .orderByDesc(Message::getId)
                    .last("LIMIT 1"));
            String preview = last == null ? "" : (last.getContent() == null || last.getContent().isBlank()
                    ? "[附件]" : last.getContent());
            return new ConversationView(c.getId(), peer, nicknames.getOrDefault(peer, "同学"), preview,
                    c.getLastMessageAt(), unreadCounts.getOrDefault(c.getId(), 0L));
        }).toList();
    }

    // ---------- 消息详情 / 已读 / 隐藏 ----------

    @Transactional
    public PageResult<MessageView> messages(Long userId, Long conversationId, long page, long size) {
        requireMember(userId, conversationId);
        Page<Message> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        IPage<Message> result = messageMapper.selectPage(pageParam, Wrappers.<Message>lambdaQuery()
                .eq(Message::getConversationId, conversationId)
                .orderByDesc(Message::getId));
        List<Message> ordered = new ArrayList<>(result.getRecords());
        Collections.reverse(ordered);
        markReadInternal(userId, conversationId);
        return new PageResult<>(toMessageViews(ordered, userId), result.getTotal(), result.getCurrent(), result.getSize());
    }

    public void markRead(Long userId, Long conversationId) {
        requireMember(userId, conversationId);
        markReadInternal(userId, conversationId);
    }

    public void hide(Long userId, Long conversationId) {
        Conversation conversation = requireMember(userId, conversationId);
        if (Objects.equals(conversation.getUserAId(), userId)) {
            conversation.setUserAHidden(1);
        } else {
            conversation.setUserBHidden(1);
        }
        conversationMapper.updateById(conversation);
        markReadInternal(userId, conversationId);
    }

    public UnreadSummary unreadSummary(Long userId) {
        long messageUnread = messageUnread(userId);
        long announcementUnread = announcementService.unreadCount(userId);
        return new UnreadSummary(messageUnread, announcementUnread, messageUnread + announcementUnread);
    }

    public FileObject requireMessageFile(Long userId, Long fileId) {
        FileObject file = fileObjectMapper.selectById(fileId);
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        List<MessageAttachment> attachments = attachmentMapper.selectList(Wrappers.<MessageAttachment>lambdaQuery()
                .eq(MessageAttachment::getFileId, fileId));
        for (MessageAttachment attachment : attachments) {
            Message message = messageMapper.selectById(attachment.getMessageId());
            if (message == null) {
                continue;
            }
            Conversation conversation = conversationMapper.selectById(message.getConversationId());
            if (conversation != null && isMember(conversation, userId)) {
                return file;
            }
        }
        throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
    }

    // ---------- 私有辅助 ----------

    private long messageUnread(Long userId) {
        Long count = messageMapper.selectCount(Wrappers.<Message>lambdaQuery()
                .eq(Message::getReceiverId, userId)
                .isNull(Message::getReadAt));
        return count == null ? 0 : count;
    }

    private void markReadInternal(Long userId, Long conversationId) {
        messageMapper.update(null, Wrappers.<Message>lambdaUpdate()
                .eq(Message::getConversationId, conversationId)
                .eq(Message::getReceiverId, userId)
                .isNull(Message::getReadAt)
                .setSql("read_at = NOW()"));
    }

    private Conversation getOrCreateConversation(Long userId, Long peerId) {
        Long a = Math.min(userId, peerId);
        Long b = Math.max(userId, peerId);
        Conversation existing = conversationMapper.selectOne(Wrappers.<Conversation>lambdaQuery()
                .eq(Conversation::getUserAId, a)
                .eq(Conversation::getUserBId, b));
        if (existing != null) {
            return existing;
        }
        Conversation conversation = new Conversation();
        conversation.setUserAId(a);
        conversation.setUserBId(b);
        conversation.setUserAHidden(0);
        conversation.setUserBHidden(0);
        try {
            conversationMapper.insert(conversation);
            return conversation;
        } catch (DuplicateKeyException ex) {
            Conversation created = conversationMapper.selectOne(Wrappers.<Conversation>lambdaQuery()
                    .eq(Conversation::getUserAId, a)
                    .eq(Conversation::getUserBId, b));
            if (created == null) {
                throw ex;
            }
            return created;
        }
    }

    private Conversation requireMember(Long userId, Long conversationId) {
        Conversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null || !isMember(conversation, userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        return conversation;
    }

    private boolean isMember(Conversation conversation, Long userId) {
        return Objects.equals(conversation.getUserAId(), userId) || Objects.equals(conversation.getUserBId(), userId);
    }

    private Long peerId(Conversation conversation, Long userId) {
        return Objects.equals(conversation.getUserAId(), userId) ? conversation.getUserBId() : conversation.getUserAId();
    }

    private List<MessageView> toMessageViews(List<Message> messages, Long currentUserId) {
        if (messages.isEmpty()) {
            return List.of();
        }
        List<Long> messageIds = messages.stream().map(Message::getId).toList();
        List<MessageAttachment> attachments = attachmentMapper.selectList(Wrappers.<MessageAttachment>lambdaQuery()
                .in(MessageAttachment::getMessageId, messageIds)
                .orderByAsc(MessageAttachment::getSortOrder, MessageAttachment::getId));
        Map<Long, FileObject> files = attachments.isEmpty() ? Map.of()
                : fileObjectMapper.selectBatchIds(attachments.stream().map(MessageAttachment::getFileId).toList())
                .stream().collect(Collectors.toMap(FileObject::getId, f -> f));
        Map<Long, List<MessageAttachmentView>> byMessage = new java.util.HashMap<>();
        for (MessageAttachment a : attachments) {
            FileObject f = files.get(a.getFileId());
            if (f == null) {
                continue;
            }
            boolean image = f.getMime() != null && f.getMime().toLowerCase().startsWith("image/");
            byMessage.computeIfAbsent(a.getMessageId(), k -> new ArrayList<>())
                    .add(new MessageAttachmentView(f.getId(), f.getOriginalName(), f.getSize(), f.getMime(), image));
        }
        return messages.stream().map(m -> new MessageView(m.getId(), m.getConversationId(), m.getSenderId(),
                m.getReceiverId(), m.getContent(), byMessage.getOrDefault(m.getId(), List.of()),
                m.getReadAt(), m.getCreatedAt(), Objects.equals(m.getSenderId(), currentUserId))).toList();
    }

    private String nickname(String nick) {
        return nick == null || nick.isBlank() ? "同学" : nick;
    }

    private String maskStudentNo(String studentNo) {
        if (studentNo == null || studentNo.isBlank()) {
            return null;
        }
        if (studentNo.length() <= 4) {
            return "****";
        }
        int keep = Math.min(4, studentNo.length() - 4);
        return studentNo.substring(0, keep) + "****" + studentNo.substring(studentNo.length() - 3);
    }
}
