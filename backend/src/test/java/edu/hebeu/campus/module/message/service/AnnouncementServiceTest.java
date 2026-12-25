package edu.hebeu.campus.module.message.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementRequest;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementView;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyAnnouncement;
import edu.hebeu.campus.module.message.entity.Announcement;
import edu.hebeu.campus.module.message.entity.AnnouncementRead;
import edu.hebeu.campus.module.message.mapper.AnnouncementMapper;
import edu.hebeu.campus.module.message.mapper.AnnouncementReadMapper;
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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnnouncementServiceTest {

    private final AnnouncementMapper announcementMapper = mock(AnnouncementMapper.class);
    private final AnnouncementReadMapper readMapper = mock(AnnouncementReadMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SensitiveWordService sensitiveWordService = mock(SensitiveWordService.class);
    private final NotificationPushService pushService = mock(NotificationPushService.class);
    private final AnnouncementService service = new AnnouncementService(announcementMapper, readMapper, userMapper,
            sensitiveWordService, pushService);

    private SysUser admin;

    @BeforeEach
    void setUp() {
        admin = new SysUser();
        admin.setId(1L);
        admin.setNickname("管理员");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(admin));
        when(readMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void publishRejectsSensitiveContent() {
        when(sensitiveWordService.contains("免费刷单")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.publish(1L, new AnnouncementRequest("通知", "免费刷单")));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(announcementMapper, never()).insert(any(Announcement.class));
        verify(pushService, never()).broadcastAnnouncement(any());
    }

    @Test
    void publishInsertsAndBroadcastsAnnouncement() {
        doAnswer(inv -> {
            Announcement a = inv.getArgument(0);
            a.setId(7L);
            return 1;
        }).when(announcementMapper).insert(any(Announcement.class));

        AnnouncementView view = service.publish(1L, new AnnouncementRequest("  期末通知  ", "请大家查看"));

        assertEquals(7L, view.id());
        assertEquals("期末通知", view.title());
        assertEquals("管理员", view.senderNickname());

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(pushService).broadcastAnnouncement(captor.capture());
        NotifyAnnouncement notify = (NotifyAnnouncement) captor.getValue();
        assertEquals(NotifyAnnouncement.TYPE, notify.type());
        assertEquals(7L, notify.id());
        assertEquals("期末通知", notify.title());
    }

    @Test
    void unreadCountCountsAnnouncementsNotYetRead() {
        Announcement a1 = announcement(1L, "一");
        Announcement a2 = announcement(2L, "二");
        Announcement a3 = announcement(3L, "三");
        when(announcementMapper.selectList(any())).thenReturn(List.of(a1, a2, a3));
        AnnouncementRead read = new AnnouncementRead();
        read.setAnnouncementId(1L);
        read.setUserId(9L);
        when(readMapper.selectList(any())).thenReturn(List.of(read));

        assertEquals(2L, service.unreadCount(9L));
    }

    @Test
    void markReadIsIdempotent() {
        Announcement announcement = announcement(5L, "公告");
        when(announcementMapper.selectById(5L)).thenReturn(announcement);
        when(readMapper.selectCount(any())).thenReturn(0L);

        service.markRead(9L, 5L);
        verify(readMapper).insert(any(AnnouncementRead.class));

        when(readMapper.selectCount(any())).thenReturn(1L);
        service.markRead(9L, 5L);
        verify(readMapper, org.mockito.Mockito.times(1)).insert(any(AnnouncementRead.class));
    }

    @Test
    void detailMarksReadAndReturnsReadFlag() {
        Announcement announcement = announcement(5L, "公告");
        when(announcementMapper.selectById(5L)).thenReturn(announcement);
        when(readMapper.selectCount(any())).thenReturn(0L);
        AnnouncementRead read = new AnnouncementRead();
        read.setAnnouncementId(5L);
        read.setUserId(9L);
        when(readMapper.selectList(any())).thenReturn(List.of(read));

        AnnouncementView view = service.detailForUser(9L, 5L);

        assertTrue(view.read());
        verify(readMapper).insert(any(AnnouncementRead.class));
    }

    @Test
    void detailRejectsMissingAnnouncement() {
        when(announcementMapper.selectById(99L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.detailForUser(9L, 99L));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    private Announcement announcement(Long id, String title) {
        Announcement a = new Announcement();
        a.setId(id);
        a.setTitle(title);
        a.setContent("正文");
        a.setSenderId(1L);
        return a;
    }
}
