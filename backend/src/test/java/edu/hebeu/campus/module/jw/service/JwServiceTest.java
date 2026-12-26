package edu.hebeu.campus.module.jw.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.JwProperties;
import edu.hebeu.campus.module.calendar.service.CalendarEventService;
import edu.hebeu.campus.module.calendar.service.CourseScheduleService;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwStatus;
import edu.hebeu.campus.module.jw.entity.JwSession;
import edu.hebeu.campus.module.jw.mapper.JwSessionMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwServiceTest {

    private static final long USER_ID = 3L;

    private final JwAdapter adapter = mock(JwAdapter.class);
    private final JwSessionMapper sessionMapper = mock(JwSessionMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final CalendarEventService calendarEventService = mock(CalendarEventService.class);
    private final CourseScheduleService courseScheduleService = mock(CourseScheduleService.class);
    private JwProperties properties;
    private JwService service;

    @BeforeEach
    void setUp() {
        properties = new JwProperties("mock", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        service = new JwService(adapter, properties, sessionMapper, userMapper, calendarEventService, courseScheduleService);
        when(adapter.code()).thenReturn("mock");
        when(adapter.requiresBinding()).thenReturn(false);
        when(adapter.isBound(anyLong())).thenReturn(true);
    }

    @Test
    void currentTermRules() {
        assertArrayEquals(new int[]{2026, 3}, JwService.currentTerm(LocalDate.of(2026, 12, 26)));
        assertArrayEquals(new int[]{2026, 3}, JwService.currentTerm(LocalDate.of(2027, 1, 5)));
        assertArrayEquals(new int[]{2026, 12}, JwService.currentTerm(LocalDate.of(2027, 3, 1)));
        assertArrayEquals(new int[]{2026, 3}, JwService.currentTerm(LocalDate.of(2026, 8, 25)));
        assertEquals("2026-2027 第一学期", service.currentTerm().name());
        assertTrue(service.currentTerm().xnm() >= 2025);
    }

    @Test
    void statusInMockMode() {
        JwSession session = new JwSession();
        session.setUserId(USER_ID);
        session.setAdapter("mock");
        session.setAutoSync(1);
        session.setLastSyncAt(LocalDateTime.of(2026, 12, 25, 7, 0));
        when(sessionMapper.selectOne(any())).thenReturn(session);

        JwStatus status = service.status(USER_ID);

        assertEquals("mock", status.mode());
        assertEquals("mock", status.adapter());
        assertFalse(status.requiresBinding());
        assertTrue(status.bound());
        assertTrue(status.autoSync());
        assertEquals(LocalDateTime.of(2026, 12, 25, 7, 0), status.lastSyncAt());
    }

    @Test
    void statusInZfModeBeforeBind() {
        JwProperties zfProps = new JwProperties("zf", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        JwService zfService = new JwService(adapter, zfProps, sessionMapper, userMapper, calendarEventService, courseScheduleService);
        when(adapter.code()).thenReturn("zf-v9");
        when(adapter.requiresBinding()).thenReturn(true);
        when(adapter.isBound(USER_ID)).thenReturn(false);
        when(sessionMapper.selectOne(any())).thenReturn(null);

        JwStatus status = zfService.status(USER_ID);

        assertEquals("zf", status.mode());
        assertTrue(status.requiresBinding());
        assertFalse(status.bound());
        assertFalse(status.autoSync());
    }

    @Test
    void bindUsesCurrentUserStudentNoWhenUsernameBlank() {
        JwProperties zfProps = new JwProperties("zf", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        JwService zfService = new JwService(adapter, zfProps, sessionMapper, userMapper, calendarEventService, courseScheduleService);
        when(adapter.requiresBinding()).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setStudentNo("230210003");
        when(userMapper.selectById(USER_ID)).thenReturn(user);

        zfService.bind(USER_ID, "  ", "pwd");

        verify(adapter).bind(USER_ID, "230210003", "pwd");
    }

    @Test
    void bindRejectedInMockMode() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.bind(USER_ID, "230210003", "pwd"));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adapter, never()).bind(anyLong(), any(), any());
    }

    @Test
    void autoSyncInMockModeCreatesSessionRow() {
        when(sessionMapper.selectOne(any())).thenReturn(null);
        when(sessionMapper.insert(any(JwSession.class))).thenAnswer(inv -> {
            JwSession s = inv.getArgument(0);
            when(sessionMapper.selectOne(any())).thenReturn(s);
            return 1;
        });

        service.setAutoSync(USER_ID, true);

        verify(sessionMapper).insert(any(JwSession.class));
    }

    @Test
    void autoSyncInZfModeRequiresBinding() {
        JwProperties zfProps = new JwProperties("zf", "https://jwglxxfwpt.hebeu.edu.cn", "key",
                Duration.ofMinutes(30), Duration.ofSeconds(5), "0 0 7 * * *");
        JwService zfService = new JwService(adapter, zfProps, sessionMapper, userMapper, calendarEventService, courseScheduleService);
        when(adapter.code()).thenReturn("zf-v9");
        when(adapter.requiresBinding()).thenReturn(true);
        when(adapter.isBound(USER_ID)).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> zfService.setAutoSync(USER_ID, true));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(sessionMapper, never()).insert(any(JwSession.class));
    }

    @Test
    void termParametersArePassedToAdapterAndValidated() {
        when(adapter.fetchGrades(USER_ID, 2026, 3)).thenReturn(List.of());
        when(adapter.fetchTimetable(USER_ID)).thenReturn(List.of());

        assertTrue(service.grades(USER_ID, 2026, 3).isEmpty());
        assertTrue(service.timetable(USER_ID, null, null).isEmpty());
        verify(adapter).fetchGrades(USER_ID, 2026, 3);
        verify(adapter).fetchTimetable(USER_ID);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.exams(USER_ID, 2026, null)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.exams(USER_ID, 2026, 2)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.grades(USER_ID, 1999, 3)).getErrorCode());
    }

    @Test
    void gradesSortPassesScoreSortToAdapterAndOrdersLocally() {
        edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade g59 = new edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade(
                "1", "计算机网络", null, "59", "0.00", "2026-2027 第一学期", "必修");
        edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade g73 = new edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade(
                "2", "人工智能导论", null, "73", "2.30", "2026-2027 第一学期", "必修");
        edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade g92 = new edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade(
                "3", "软件测试技术", null, "92", "4.20", "2026-2027 第一学期", "必修");
        edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade gLevel = new edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade(
                "4", "大学英语", null, "优秀", "4.50", "2026-2027 第一学期", "必修");
        when(adapter.fetchGrades(USER_ID, 2026, 3, "cj", "desc")).thenReturn(List.of(g59, gLevel, g73, g92));
        when(adapter.fetchGrades(USER_ID, 2026, 3, "cj", "asc")).thenReturn(List.of(g92, g73, gLevel, g59));

        assertEquals(List.of("优秀", "92", "73", "59"),
                service.grades(USER_ID, 2026, 3, "score_desc").stream().map(g -> g.score()).toList());
        assertEquals(List.of("59", "73", "92", "优秀"),
                service.grades(USER_ID, 2026, 3, "score_asc").stream().map(g -> g.score()).toList());
        verify(adapter).fetchGrades(USER_ID, 2026, 3, "cj", "desc");
        verify(adapter).fetchGrades(USER_ID, 2026, 3, "cj", "asc");

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.grades(USER_ID, 2026, 3, "unknown")).getErrorCode());
    }

    @Test
    void importExamsAndTimetableDelegateAndTouchLastSync() {
        JwSession session = new JwSession();
        session.setUserId(USER_ID);
        session.setAdapter("mock");
        when(sessionMapper.selectOne(any())).thenReturn(session);
        when(calendarEventService.importExams(USER_ID)).thenReturn(2);
        when(courseScheduleService.importCourses(USER_ID)).thenReturn(5);

        assertEquals(2, service.importExams(USER_ID));
        assertEquals(5, service.importTimetable(USER_ID));
        verify(sessionMapper, org.mockito.Mockito.times(2)).updateById(session);
        assertTrue(session.getLastSyncAt() != null);
    }

    @Test
    void autoSyncAllContinuesWhenOneUserFails() {
        JwSession ok = new JwSession();
        ok.setUserId(1L);
        ok.setAdapter("mock");
        ok.setAutoSync(1);
        JwSession bad = new JwSession();
        bad.setUserId(2L);
        bad.setAdapter("mock");
        bad.setAutoSync(1);
        when(sessionMapper.selectList(any())).thenReturn(List.of(ok, bad));
        doAnswer(inv -> {
            if (Long.valueOf(1L).equals(inv.getArgument(0))) {
                return 3;
            }
            throw new BusinessException(ErrorCode.JW_UNAVAILABLE, "教务系统暂不可用");
        }).when(calendarEventService).importExams(anyLong());

        assertEquals(1, service.autoSyncAll());
        verify(calendarEventService).importExams(1L);
        verify(calendarEventService).importExams(2L);
    }
}
