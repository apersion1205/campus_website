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
import static org.mockito.ArgumentMatchers.eq;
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

    @Test
    void publishTargetedAnnouncementPushesOnlyMatchingUsers() {
        doAnswer(inv -> {
            Announcement a = inv.getArgument(0);
            a.setId(8L);
            return 1;
        }).when(announcementMapper).insert(any(Announcement.class));
        SysUser matched = new SysUser();
        matched.setId(9L);
        matched.setCollege("计算机学院");
        when(userMapper.selectList(any())).thenReturn(List.of(matched));
        when(userMapper.selectCount(any())).thenReturn(1L);

        AnnouncementView view = service.publish(1L,
                new AnnouncementRequest("定向通知", "仅计算机学院可见", "计算机学院", null, true));

        assertEquals("计算机学院", view.targetCollege());
        assertEquals(true, view.important());
        verify(pushService).pushToUser(eq(9L), any());
        verify(pushService, never()).broadcastAnnouncement(any());
    }

    @Test
    void detailRejectsUserOutsideTargetAudience() {
        Announcement announcement = announcement(6L, "定向公告");
        announcement.setTargetCollege("计算机学院");
        when(announcementMapper.selectById(6L)).thenReturn(announcement);
        SysUser other = new SysUser();
        other.setId(9L);
        other.setCollege("土木学院");
        when(userMapper.selectById(9L)).thenReturn(other);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.detailForUser(9L, 6L));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        verify(readMapper, never()).insert(any(AnnouncementRead.class));
    }

    @Test
    void importantUnreadReturnsOnlyUnreadImportantAnnouncements() {
        Announcement a1 = announcement(11L, "重要一");
        a1.setImportant(1);
        Announcement a2 = announcement(12L, "重要二");
        a2.setImportant(1);
        when(announcementMapper.selectList(any())).thenReturn(List.of(a1, a2));
        AnnouncementRead read = new AnnouncementRead();
        read.setAnnouncementId(11L);
        read.setUserId(9L);
        when(readMapper.selectList(any())).thenReturn(List.of(read));

        List<AnnouncementView> unread = service.importantUnread(9L);

        assertEquals(1, unread.size());
        assertEquals(12L, unread.get(0).id());
        assertEquals(true, unread.get(0).important());
        assertEquals("正文", unread.get(0).content());
    }
}
