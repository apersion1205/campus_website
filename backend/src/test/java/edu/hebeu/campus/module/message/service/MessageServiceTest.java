package edu.hebeu.campus.module.message.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.message.dto.MessageDtos.MessageView;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyMessage;
import edu.hebeu.campus.module.message.dto.MessageDtos.UnreadSummary;
import edu.hebeu.campus.module.message.dto.MessageDtos.UserBrief;
import edu.hebeu.campus.module.message.entity.Conversation;
import edu.hebeu.campus.module.message.entity.Message;
import edu.hebeu.campus.module.message.mapper.ConversationMapper;
import edu.hebeu.campus.module.message.mapper.MessageAttachmentMapper;
import edu.hebeu.campus.module.message.mapper.MessageMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageServiceTest {

    private static final long SENDER = 5L;
    private static final long RECEIVER = 3L;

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

    private SysUser sender;
    private SysUser receiver;

    @BeforeEach
    void setUp() {
        sender = user(RECEIVER == SENDER ? 0 : SENDER, "小李", "230210005");
        receiver = user(RECEIVER, "小张", "230210003");
        when(userMapper.selectById(RECEIVER)).thenReturn(receiver);
        when(userMapper.selectById(SENDER)).thenReturn(sender);
        when(attachmentMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId(21L);
            m.setCreatedAt(java.time.LocalDateTime.now());
            return 1;
        }).when(messageMapper).insert(any(Message.class));
        when(announcementService.unreadCount(anyLong())).thenReturn(0L);
    }

    private SysUser user(Long id, String nickname, String studentNo) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setNickname(nickname);
        u.setStudentNo(studentNo);
        u.setStatus("ACTIVE");
        return u;
    }

    @Test
    void sendRejectsSelfMessage() {
        when(userMapper.selectById(SENDER)).thenReturn(sender);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.send(SENDER, SENDER, "你好", null));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(messageMapper, never()).insert(any(Message.class));
    }

    @Test
    void sendRejectsBlankContentWithoutAttachments() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.send(SENDER, RECEIVER, "   ", List.of()));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(messageMapper, never()).insert(any(Message.class));
    }

    @Test
    void sendRejectsSensitiveWord() {
        when(sensitiveWordService.contains("加微信聊")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.send(SENDER, RECEIVER, "加微信聊", null));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(messageMapper, never()).insert(any(Message.class));
        verify(conversationMapper, never()).insert(any(Conversation.class));
    }

    @Test
    void sendRejectsDisabledReceiver() {
        receiver.setStatus("DISABLED");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.send(SENDER, RECEIVER, "你好", null));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void sendCreatesConversationWithOrderedPairAndPushesNotification() {
        when(conversationMapper.selectOne(any())).thenReturn(null);
        doAnswer(inv -> {
            Conversation c = inv.getArgument(0);
            c.setId(11L);
            return 1;
        }).when(conversationMapper).insert(any(Conversation.class));
        when(messageMapper.selectCount(any())).thenReturn(1L);
        when(announcementService.unreadCount(RECEIVER)).thenReturn(2L);

        MessageView view = service.send(SENDER, RECEIVER, "你好呀", null);

        ArgumentCaptor<Conversation> convCaptor = ArgumentCaptor.forClass(Conversation.class);
        verify(conversationMapper).insert(convCaptor.capture());
        assertEquals(RECEIVER, convCaptor.getValue().getUserAId());
        assertEquals(SENDER, convCaptor.getValue().getUserBId());

        assertNotNull(view);
        assertEquals(21L, view.id());
        assertEquals(11L, view.conversationId());
        assertTrue(view.mine());

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(pushService).pushToUser(eq(RECEIVER), payloadCaptor.capture());
        NotifyMessage notify = (NotifyMessage) payloadCaptor.getValue();
        assertEquals(NotifyMessage.TYPE, notify.type());
        assertEquals(11L, notify.conversationId());
        assertEquals(SENDER, notify.senderId());
        assertEquals("小李", notify.senderNickname());
        assertEquals("你好呀", notify.preview());
        assertEquals(1L, notify.unreadCount());
        assertEquals(2L, notify.announcementUnread());
    }

    @Test
    void sendReusesExistingConversationAndUnhidesIt() {
        Conversation existing = new Conversation();
        existing.setId(9L);
        existing.setUserAId(RECEIVER);
        existing.setUserBId(SENDER);
        existing.setUserAHidden(1);
        existing.setUserBHidden(1);
        when(conversationMapper.selectOne(any())).thenReturn(existing);

        service.send(SENDER, RECEIVER, "在吗", null);

        verify(conversationMapper, never()).insert(any(Conversation.class));
        assertEquals(0, existing.getUserAHidden());
        assertEquals(0, existing.getUserBHidden());
        verify(conversationMapper).updateById(existing);
    }

    @Test
    void messagesMarksIncomingAsReadAndReturnsAscendingOrder() {
        Conversation conversation = conversation(9L, 1L, 2L);
        when(conversationMapper.selectById(9L)).thenReturn(conversation);
        Message first = message(1L, 9L, 2L, 1L, "第一条");
        Message second = message(2L, 9L, 1L, 2L, "第二条");
        Page<Message> page = new Page<>(1, 50);
        page.setRecords(List.of(second, first));
        page.setTotal(2);
        doReturn(page).when(messageMapper).selectPage(any(), any());

        PageResult<MessageView> result = service.messages(1L, 9L, 1, 50);

        assertEquals(2, result.records().size());
        assertEquals(1L, result.records().get(0).id());
        assertEquals(2L, result.records().get(1).id());
        assertFalse(result.records().get(0).mine());
        assertTrue(result.records().get(1).mine());
        verify(messageMapper).update(isNull(), any());
    }

    @Test
    void nonMemberCannotReadConversation() {
        when(conversationMapper.selectById(9L)).thenReturn(conversation(9L, 1L, 2L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.messages(3L, 9L, 1, 50));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        verify(messageMapper, never()).selectPage(any(), any());
    }

    @Test
    void hideSetsFlagForCurrentUserAndMarksRead() {
        Conversation conversation = conversation(9L, 1L, 2L);
        when(conversationMapper.selectById(9L)).thenReturn(conversation);

        service.hide(2L, 9L);

        assertEquals(0, conversation.getUserAHidden());
        assertEquals(1, conversation.getUserBHidden());
        verify(conversationMapper).updateById(conversation);
        verify(messageMapper).update(isNull(), any());
    }

    @Test
    void searchUsersMasksStudentNo() {
        when(userMapper.selectList(any())).thenReturn(List.of(receiver));

        List<UserBrief> result = service.searchUsers(SENDER, "2302");

        assertEquals(1, result.size());
        assertEquals("小张", result.get(0).nickname());
        assertEquals("2302****003", result.get(0).studentNoMasked());
    }

    @Test
    void searchUsersReturnsEmptyForBlankKeyword() {
        assertTrue(service.searchUsers(SENDER, "  ").isEmpty());
        verify(userMapper, never()).selectList(any());
    }

    @Test
    void unreadSummaryCombinesMessageAndAnnouncementUnread() {
        when(messageMapper.selectCount(any())).thenReturn(3L);
        when(announcementService.unreadCount(SENDER)).thenReturn(2L);

        UnreadSummary summary = service.unreadSummary(SENDER);

        assertEquals(3L, summary.messageUnread());
        assertEquals(2L, summary.announcementUnread());
        assertEquals(5L, summary.total());
    }

    private Conversation conversation(Long id, Long a, Long b) {
        Conversation c = new Conversation();
        c.setId(id);
        c.setUserAId(a);
        c.setUserBId(b);
        c.setUserAHidden(0);
        c.setUserBHidden(0);
        return c;
    }

    private Message message(Long id, Long conversationId, Long senderId, Long receiverId, String content) {
        Message m = new Message();
        m.setId(id);
        m.setConversationId(conversationId);
        m.setSenderId(senderId);
        m.setReceiverId(receiverId);
        m.setContent(content);
        return m;
    }
}
