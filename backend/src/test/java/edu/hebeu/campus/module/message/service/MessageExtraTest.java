package edu.hebeu.campus.module.message.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.message.dto.MessageDtos.ConversationView;
import edu.hebeu.campus.module.message.dto.MessageDtos.MessageView;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyMessage;
import edu.hebeu.campus.module.message.entity.Conversation;
import edu.hebeu.campus.module.message.entity.Message;
import edu.hebeu.campus.module.message.entity.MessageAttachment;
import edu.hebeu.campus.module.message.mapper.ConversationMapper;
import edu.hebeu.campus.module.message.mapper.MessageAttachmentMapper;
import edu.hebeu.campus.module.message.mapper.MessageMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MessageService 补充测试：会话列表、附件消息、附件下载鉴权、系统消息。
 */
class MessageExtraTest {

    private final ConversationMapper conversationMapper = mock(ConversationMapper.class);
    private final MessageMapper messageMapper = mock(MessageMapper.class);
    private final MessageAttachmentMapper attachmentMapper = mock(MessageAttachmentMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final FileObjectMapper fileObjectMapper = mock(FileObjectMapper.class);
    private final StoredFileService storedFileService = mock(StoredFileService.class);
    private final SensitiveWordService sensitiveWordService = mock(SensitiveWordService.class);
    private final NotificationPushService pushService = mock(NotificationPushService.class);
    private final AnnouncementService announcementService = mock(AnnouncementService.class);
    private final MessageService service = new MessageService(conversationMapper, messageMapper, attachmentMapper,
            userMapper, fileObjectMapper, storedFileService, sensitiveWordService, pushService, announcementService);

    private SysUser user(Long id, String nickname, String status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setNickname(nickname);
        u.setStatus(status);
        return u;
    }

    private Conversation conversation(Long id, Long a, Long b) {
        Conversation c = new Conversation();
        c.setId(id);
        c.setUserAId(a);
        c.setUserBId(b);
        c.setUserAHidden(0);
        c.setUserBHidden(0);
        c.setLastMessageAt(LocalDateTime.now());
        return c;
    }

    @BeforeEach
    void setUp() {
        when(attachmentMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId(21L);
            m.setCreatedAt(LocalDateTime.now());
            return 1;
        }).when(messageMapper).insert(any(Message.class));
    }

    @Test
    void conversationsListPeerNicknameLastPreviewAndUnreadCount() {
        Conversation c1 = conversation(9L, 1L, 2L);
        Conversation c2 = conversation(10L, 3L, 1L);
        when(conversationMapper.selectList(any())).thenReturn(List.of(c1, c2));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(2L, "小张", "ACTIVE"), user(3L, "小李", "ACTIVE")));
        Message unread = new Message();
        unread.setConversationId(9L);
        unread.setSenderId(2L);
        unread.setReceiverId(1L);
        unread.setContent("未读消息");
        when(messageMapper.selectList(any())).thenReturn(List.of(unread));
        Message last1 = new Message();
        last1.setContent("最后一条");
        Message last2 = new Message();
        last2.setContent("");
        when(messageMapper.selectOne(any())).thenReturn(last1, last2);

        List<ConversationView> views = service.conversations(1L);

        assertEquals(2, views.size());
        ConversationView v1 = views.get(0);
        assertEquals(2L, v1.peerId());
        assertEquals("小张", v1.peerNickname());
        assertEquals("最后一条", v1.lastMessagePreview());
        assertEquals(1L, v1.unreadCount());
        ConversationView v2 = views.get(1);
        assertEquals(3L, v2.peerId());
        assertEquals("小李", v2.peerNickname());
        assertEquals("[附件]", v2.lastMessagePreview());
        assertEquals(0L, v2.unreadCount());
    }

    @Test
    void conversationsEmptyReturnsEmptyWithoutPeerQuery() {
        when(conversationMapper.selectList(any())).thenReturn(List.of());
        assertTrue(service.conversations(1L).isEmpty());
        verify(userMapper, never()).selectBatchIds(any());
    }

    @Test
    void messagesIncludeImageAttachmentViews() {
        when(conversationMapper.selectById(9L)).thenReturn(conversation(9L, 1L, 2L));
        Message message = new Message();
        message.setId(21L);
        message.setConversationId(9L);
        message.setSenderId(2L);
        message.setReceiverId(1L);
        message.setContent("看图片");
        message.setCreatedAt(LocalDateTime.now());
        Page<Message> page = new Page<>(1, 50);
        page.setRecords(List.of(message));
        page.setTotal(1);
        doReturn(page).when(messageMapper).selectPage(any(), any());
        MessageAttachment attachment = new MessageAttachment();
        attachment.setId(31L);
        attachment.setMessageId(21L);
        attachment.setFileId(77L);
        when(attachmentMapper.selectList(any())).thenReturn(List.of(attachment));
        FileObject file = new FileObject();
        file.setId(77L);
        file.setOriginalName("pic.png");
        file.setMime("image/png");
        file.setSize(10L);
        when(fileObjectMapper.selectBatchIds(any())).thenReturn(List.of(file));

        var result = service.messages(1L, 9L, 1, 50);

        MessageView view = result.records().get(0);
        assertEquals(1, view.attachments().size());
        assertTrue(view.attachments().get(0).image());
        assertEquals("pic.png", view.attachments().get(0).fileName());
        assertFalse(view.mine());
    }

    @Test
    void sendAttachmentOnlyMessageUsesPreviewPlaceholder() {
        SysUser receiver = user(3L, "小张", "ACTIVE");
        SysUser sender = user(5L, "小李", "ACTIVE");
        when(userMapper.selectById(3L)).thenReturn(receiver);
        when(userMapper.selectById(5L)).thenReturn(sender);
        Conversation existing = conversation(9L, 3L, 5L);
        when(conversationMapper.selectOne(any())).thenReturn(existing);
        FileObject stored = new FileObject();
        stored.setId(77L);
        stored.setOriginalName("pic.png");
        stored.setMime("image/png");
        stored.setSize(3L);
        when(storedFileService.store(any(), eq(5L), eq("message"), any(), anyLong())).thenReturn(stored);
        MessageAttachment attachment = new MessageAttachment();
        attachment.setMessageId(21L);
        attachment.setFileId(77L);
        when(attachmentMapper.selectList(any())).thenReturn(List.of(attachment));
        when(fileObjectMapper.selectBatchIds(any())).thenReturn(List.of(stored));

        MockMultipartFile file = new MockMultipartFile("files", "pic.png", "image/png", new byte[]{1, 2, 3});
        MessageView view = service.send(5L, 3L, null, List.of(file));

        assertEquals("", view.content());
        assertEquals(1, view.attachments().size());
        ArgumentCaptor<Object> pushCaptor = ArgumentCaptor.forClass(Object.class);
        verify(pushService).pushToUser(eq(3L), pushCaptor.capture());
        NotifyMessage notify = (NotifyMessage) pushCaptor.getValue();
        assertEquals("[附件]", notify.preview());
    }

    @Test
    void sendRejectsTooManyFilesAndTooLongContent() {
        when(userMapper.selectById(3L)).thenReturn(user(3L, "小张", "ACTIVE"));
        List<org.springframework.web.multipart.MultipartFile> files = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> (org.springframework.web.multipart.MultipartFile) new MockMultipartFile("files", "f" + i + ".txt", "text/plain", new byte[]{1}))
                .toList();
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.send(5L, 3L, "hi", files)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.send(5L, 3L, "a".repeat(2001), null)).getErrorCode());
        verify(messageMapper, never()).insert(any(Message.class));
    }

    @Test
    void requireMessageFileOnlyForConversationMembers() {
        FileObject file = new FileObject();
        file.setId(7L);
        when(fileObjectMapper.selectById(7L)).thenReturn(file);
        MessageAttachment attachment = new MessageAttachment();
        attachment.setMessageId(21L);
        attachment.setFileId(7L);
        when(attachmentMapper.selectList(any())).thenReturn(List.of(attachment));
        Message message = new Message();
        message.setId(21L);
        message.setConversationId(9L);
        when(messageMapper.selectById(21L)).thenReturn(message);
        when(conversationMapper.selectById(9L)).thenReturn(conversation(9L, 1L, 2L));

        assertEquals(7L, service.requireMessageFile(1L, 7L).getId());
        assertEquals(7L, service.requireMessageFile(2L, 7L).getId());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.requireMessageFile(3L, 7L)).getErrorCode());

        when(attachmentMapper.selectList(any())).thenReturn(List.of());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.requireMessageFile(1L, 7L)).getErrorCode());

        when(fileObjectMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.requireMessageFile(1L, 404L)).getErrorCode());
    }

    @Test
    void sendSystemMessageSkipsSelfAndInactiveReceiverAndTruncatesLongText() {
        service.sendSystemMessage(5L, 5L, "self");
        verify(messageMapper, never()).insert(any(Message.class));

        when(userMapper.selectById(3L)).thenReturn(user(3L, "小张", "DISABLED"));
        service.sendSystemMessage(5L, 3L, "disabled");
        verify(messageMapper, never()).insert(any(Message.class));

        when(userMapper.selectById(3L)).thenReturn(user(3L, "小张", "ACTIVE"));
        when(userMapper.selectById(5L)).thenReturn(user(5L, "小李", "ACTIVE"));
        when(conversationMapper.selectOne(any())).thenReturn(conversation(9L, 3L, 5L));
        service.sendSystemMessage(5L, 3L, "x".repeat(2500));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messageMapper).insert(captor.capture());
        assertEquals(2000, captor.getValue().getContent().length());
        verify(pushService).pushToUser(eq(3L), any(NotifyMessage.class));
    }

    @Test
    void sendSystemMessageIgnoresBlankContent() {
        when(userMapper.selectById(3L)).thenReturn(user(3L, "小张", "ACTIVE"));
        service.sendSystemMessage(5L, 3L, "   ");
        verify(messageMapper, never()).insert(any(Message.class));
        verify(pushService, never()).pushToUser(anyLong(), any());
    }
}
