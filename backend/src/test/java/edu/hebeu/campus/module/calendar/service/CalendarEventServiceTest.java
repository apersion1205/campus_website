package edu.hebeu.campus.module.calendar.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.EventRequest;
import edu.hebeu.campus.module.calendar.entity.CalendarEvent;
import edu.hebeu.campus.module.calendar.mapper.CalendarEventMapper;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CalendarEventServiceTest {

    private static final long USER_ID = 7L;

    private final CalendarEventMapper mapper = mock(CalendarEventMapper.class);
    private final JwAdapter jwAdapter = mock(JwAdapter.class);
    private final CalendarEventService service = new CalendarEventService(mapper, jwAdapter);

    private final LocalDateTime t9 = LocalDateTime.of(2026, 12, 28, 9, 0);
    private final LocalDateTime t11 = LocalDateTime.of(2026, 12, 28, 11, 0);

    @BeforeEach
    void setUp() {
        when(mapper.insert(any(CalendarEvent.class))).thenReturn(1);
    }

    @Test
    void createExamEventSucceedsWhenNoOverlap() {
        when(mapper.selectList(any())).thenReturn(List.of());

        CalendarEvent event = service.create(USER_ID, new EventRequest("数据结构 期末考试", "EXAM", t9, t11, "J01", null));

        assertEquals("EXAM", event.getEventType());
        assertEquals(CalendarEventService.SOURCE_MANUAL, event.getSource());
        verify(mapper).insert(any(CalendarEvent.class));
    }

    @Test
    void createExamEventRejectedWhenOverlappingExistingExam() {
        CalendarEvent existing = new CalendarEvent();
        existing.setId(1L);
        existing.setUserId(USER_ID);
        existing.setTitle("操作系统 期末考试");
        existing.setEventType("EXAM");
        when(mapper.selectList(any())).thenReturn(List.of(existing));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(USER_ID, new EventRequest("数据结构 期末考试", "EXAM", t9, t11, null, null)));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(mapper, never()).insert(any(CalendarEvent.class));
    }

    @Test
    void customEventIsAllowedToOverlapExam() {
        when(mapper.selectList(any())).thenReturn(List.of());

        CalendarEvent event = service.create(USER_ID, new EventRequest("社团活动", "CUSTOM", t9, t11, null, null));

        assertEquals("CUSTOM", event.getEventType());
        verify(mapper).insert(any(CalendarEvent.class));
    }

    @Test
    void createRejectsInvalidTimeRange() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(USER_ID, new EventRequest("x", "CUSTOM", t11, t9, null, null)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    @Test
    void importExamsInsertsNewAndSkipsConflicting() {
        JwExam first = new JwExam("jw-1", "数据结构 期末考试", "EXAM", t9, t11, "J01", null);
        JwExam second = new JwExam("jw-2", "操作系统 期末考试", "EXAM", t9.plusHours(1), t11.plusHours(1), "J02", null);
        when(jwAdapter.fetchExams(USER_ID)).thenReturn(List.of(first, second));
        when(mapper.selectOne(any())).thenReturn(null);
        CalendarEvent conflict = new CalendarEvent();
        conflict.setTitle("已有考试");
        when(mapper.selectList(any())).thenReturn(List.of(), List.of(conflict));

        int imported = service.importExams(USER_ID);

        assertEquals(1, imported);
        verify(mapper, times(1)).insert(any(CalendarEvent.class));
    }

    @Test
    void importExamsUpdatesExistingRecordByIdempotentKey() {
        JwExam exam = new JwExam("jw-1", "数据结构 期末考试", "EXAM", t9, t11, "J01", null);
        when(jwAdapter.fetchExams(USER_ID)).thenReturn(List.of(exam));
        CalendarEvent existing = new CalendarEvent();
        existing.setId(5L);
        existing.setUserId(USER_ID);
        existing.setJwEventId("jw-1");
        when(mapper.selectOne(any())).thenReturn(existing);
        when(mapper.selectList(any())).thenReturn(List.of());

        int imported = service.importExams(USER_ID);

        assertEquals(1, imported);
        verify(mapper, never()).insert(any(CalendarEvent.class));
        verify(mapper).updateById(existing);
        assertEquals(CalendarEventService.SOURCE_JW_IMPORT, existing.getSource());
    }

    @Test
    void deleteRejectsEventOwnedByAnotherUser() {
        CalendarEvent other = new CalendarEvent();
        other.setId(9L);
        other.setUserId(99L);
        when(mapper.selectById(9L)).thenReturn(other);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(USER_ID, 9L));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        verify(mapper, never()).deleteById(anyLong());
    }
}
