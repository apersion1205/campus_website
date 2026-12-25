package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackHandleRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackView;
import edu.hebeu.campus.module.library.entity.Feedback;
import edu.hebeu.campus.module.library.mapper.FeedbackMapper;
import edu.hebeu.campus.module.message.service.MessageService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedbackServiceTest {

    private final FeedbackMapper mapper = mock(FeedbackMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final MessageService messageService = mock(MessageService.class);
    private final FeedbackService service = new FeedbackService(mapper, userMapper, messageService);

    @BeforeEach
    void setUp() {
        doAnswer(inv -> {
            Feedback f = inv.getArgument(0);
            f.setId(10L);
            return 1;
        }).when(mapper).insert(any(Feedback.class));
    }

    @Test
    void submitCreatesPendingFeedbackForGuest() {
        FeedbackView view = service.submit(null, new FeedbackRequest("REPORT", " 举报内容 ", "具体描述", "POST", 5L, " "));

        assertEquals(10L, view.id());
        assertEquals(FeedbackService.STATUS_PENDING, view.status());
        assertEquals("举报内容", view.title());
        assertEquals("游客", view.submitterNickname());
        assertEquals("POST", view.targetType());
        assertEquals(5L, view.targetId());
    }

    @Test
    void mineResolvesSubmitterNickname() {
        Feedback feedback = feedback(10L, 3L, "BUG", "缺陷");
        when(mapper.selectList(any())).thenReturn(List.of(feedback));
        SysUser user = new SysUser();
        user.setId(3L);
        user.setNickname("小明");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        List<FeedbackView> views = service.mine(3L);

        assertEquals(1, views.size());
        assertEquals("小明", views.get(0).submitterNickname());
    }

    @Test
    void handleMissingFeedbackNotFound() {
        when(mapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.handle(404L, 1L, new FeedbackHandleRequest("RESOLVED", "已处理"))).getErrorCode());
    }

    @Test
    void handleSendsInAppMessageToSubmitterWhenReplyProvided() {
        when(mapper.selectById(10L)).thenReturn(feedback(10L, 3L, "BUG", "样式问题"));

        FeedbackView view = service.handle(10L, 1L, new FeedbackHandleRequest("RESOLVED", "已修复，感谢反馈"));

        assertEquals("RESOLVED", view.status());
        assertEquals("已修复，感谢反馈", view.adminReply());
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(messageService).sendSystemMessage(eq(1L), eq(3L), text.capture());
        assertTrue(text.getValue().contains("样式问题"));
        assertTrue(text.getValue().contains("已解决"));
        assertTrue(text.getValue().contains("已修复，感谢反馈"));
    }

    @Test
    void handleWithoutReplyStillNotifiesStatusChange() {
        when(mapper.selectById(10L)).thenReturn(feedback(10L, 3L, "BUG", "样式问题"));

        service.handle(10L, 1L, new FeedbackHandleRequest("CLOSED", null));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(messageService).sendSystemMessage(eq(1L), eq(3L), text.capture());
        assertTrue(text.getValue().contains("已关闭"));
        assertTrue(!text.getValue().contains("回复："));
    }

    @Test
    void handleGuestFeedbackDoesNotNotify() {
        when(mapper.selectById(10L)).thenReturn(feedback(10L, null, "OTHER", "游客反馈"));

        service.handle(10L, 1L, new FeedbackHandleRequest("RESOLVED", "已处理"));

        verify(messageService, never()).sendSystemMessage(anyLong(), anyLong(), any());
    }

    @Test
    void handleStillSucceedsWhenNotificationFails() {
        when(mapper.selectById(10L)).thenReturn(feedback(10L, 3L, "BUG", "样式问题"));
        org.mockito.Mockito.doThrow(new IllegalStateException("push down"))
                .when(messageService).sendSystemMessage(eq(1L), eq(3L), contains("反馈处理通知"));

        FeedbackView view = service.handle(10L, 1L, new FeedbackHandleRequest("RESOLVED", "已处理"));

        assertEquals("RESOLVED", view.status());
    }

    @Test
    void listFiltersByStatusAndType() {
        when(mapper.selectList(any())).thenReturn(List.of());
        assertTrue(service.list("PENDING", "REPORT").isEmpty());
        verify(mapper).selectList(any());
    }

    private Feedback feedback(Long id, Long userId, String type, String title) {
        Feedback feedback = new Feedback();
        feedback.setId(id);
        feedback.setUserId(userId);
        feedback.setType(type);
        feedback.setTitle(title);
        feedback.setContent("内容");
        feedback.setStatus("PENDING");
        return feedback;
    }
}
