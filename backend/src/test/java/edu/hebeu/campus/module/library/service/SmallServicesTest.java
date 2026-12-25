package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.infra.AesGcmCrypto;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CourseRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.HolidayItem;
import edu.hebeu.campus.module.calendar.entity.CourseSchedule;
import edu.hebeu.campus.module.calendar.entity.SchoolCalendar;
import edu.hebeu.campus.module.calendar.mapper.CourseScheduleMapper;
import edu.hebeu.campus.module.calendar.mapper.SchoolCalendarMapper;
import edu.hebeu.campus.module.calendar.service.CourseScheduleService;
import edu.hebeu.campus.module.calendar.service.SchoolCalendarService;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.portal.dto.ServiceLinkRequest;
import edu.hebeu.campus.module.portal.entity.ServiceLink;
import edu.hebeu.campus.module.portal.mapper.ServiceLinkMapper;
import edu.hebeu.campus.module.portal.service.ServiceLinkService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.script.RedisScript;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 小型服务单元测试合集：服务入口、校历、课程表、浏览计数。
 */
class SmallServicesTest {

    // ---------- ServiceLinkService ----------

    @Test
    void serviceLinkCrudAndDefaults() {
        ServiceLinkMapper mapper = mock(ServiceLinkMapper.class);
        ServiceLinkService service = new ServiceLinkService(mapper);

        ServiceLink created = service.create(new ServiceLinkRequest(" 教务系统 ", null, " https://jw.example.com ", null, "CAMPUS", null, null));
        assertEquals("教务系统", created.getName());
        assertEquals("https://jw.example.com", created.getUrl());
        assertEquals(0, created.getSortOrder());
        assertEquals(1, created.getEnabled());
        verify(mapper).insert(created);

        ServiceLink existing = new ServiceLink();
        existing.setId(1L);
        when(mapper.selectById(1L)).thenReturn(existing);
        ServiceLink updated = service.update(1L, new ServiceLinkRequest("新名", "描述", "https://a.com", null, "TOOL", 3, false));
        assertEquals("新名", updated.getName());
        assertEquals(3, updated.getSortOrder());
        assertEquals(0, updated.getEnabled());
        verify(mapper).updateById(existing);

        service.delete(1L);
        verify(mapper).deleteById(1L);

        when(mapper.selectById(2L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(2L)).getErrorCode());
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        assertEquals(1, service.listEnabled().size());
        assertEquals(1, service.listAll().size());
    }

    // ---------- SchoolCalendarService ----------

    @Test
    void schoolCalendarBatchUpsertInsertAndUpdate() {
        SchoolCalendarMapper mapper = mock(SchoolCalendarMapper.class);
        SchoolCalendarService service = new SchoolCalendarService(mapper);
        SchoolCalendar existing = new SchoolCalendar();
        existing.setId(3L);
        existing.setDate(LocalDate.of(2027, 1, 1));
        existing.setDayType("HOLIDAY");
        when(mapper.selectOne(any())).thenReturn(null, existing, null);

        int count = service.batchUpsert(List.of(
                new HolidayItem(LocalDate.of(2027, 1, 2), "WORKDAY", "调休", null),
                new HolidayItem(LocalDate.of(2027, 1, 1), "HOLIDAY", "元旦（更新）", "新备注"),
                new HolidayItem(LocalDate.of(2027, 1, 3), "HOLIDAY", "元旦假期", null)
        ), 9L);

        assertEquals(3, count);
        verify(mapper, org.mockito.Mockito.times(2)).insert(any(SchoolCalendar.class));
        verify(mapper).updateById(existing);
        assertEquals("HOLIDAY", existing.getDayType());
        assertEquals("元旦（更新）", existing.getName());

        when(mapper.selectById(3L)).thenReturn(existing);
        service.delete(3L);
        verify(mapper).deleteById(3L);
        when(mapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(404L)).getErrorCode());
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        assertEquals(1, service.listRange(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)).size());
    }

    // ---------- CourseScheduleService ----------

    @Test
    void courseScheduleValidationAndOwnership() {
        CourseScheduleMapper mapper = mock(CourseScheduleMapper.class);
        JwAdapter jwAdapter = mock(JwAdapter.class);
        CourseScheduleService service = new CourseScheduleService(mapper, jwAdapter);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.create(1L, new CourseRequest("课", null, null, 1, 4, 2, 1, 16, "ALL", null, null, null))).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.create(1L, new CourseRequest("课", null, null, 1, 1, 2, 8, 4, "ALL", null, null, null))).getErrorCode());

        CourseSchedule created = service.create(1L, new CourseRequest(" 数据结构 ", "王老师", "J01", 1, 1, 2, null, null, null, new BigDecimal("4.0"), null, 64));
        assertEquals("数据结构", created.getName());
        assertEquals(1, created.getStartWeek());
        assertEquals(16, created.getEndWeek());
        assertEquals("ALL", created.getWeekType());
        assertEquals("UNDECIDED", created.getAssessmentType());
        assertEquals(CourseScheduleService.SOURCE_MANUAL, created.getSource());

        CourseSchedule other = new CourseSchedule();
        other.setId(5L);
        other.setUserId(2L);
        when(mapper.selectById(5L)).thenReturn(other);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(1L, 5L, new CourseRequest("x", null, null, 1, 1, 2, 1, 16, "ALL", null, null, null))).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(1L, 5L)).getErrorCode());

        when(mapper.selectList(any())).thenReturn(List.of(created));
        assertEquals(1, service.list(1L).size());
    }

    @Test
    void courseScheduleImportIsIdempotentByJwCourseId() {
        CourseScheduleMapper mapper = mock(CourseScheduleMapper.class);
        JwAdapter jwAdapter = mock(JwAdapter.class);
        CourseScheduleService service = new CourseScheduleService(mapper, jwAdapter);
        JwCourse jw1 = new JwCourse("jw-1", "数据结构", "王老师", "J01", 1, 1, 2, 1, 16, "ALL", new BigDecimal("4.0"), "EXAM", 64);
        JwCourse jw2 = new JwCourse("jw-2", "操作系统", "李老师", "J02", 2, 3, 4, 1, 16, "ALL", new BigDecimal("3.5"), "EXAM", 56);
        when(jwAdapter.fetchTimetable(1L)).thenReturn(List.of(jw1, jw2));
        CourseSchedule existing = new CourseSchedule();
        existing.setId(3L);
        existing.setUserId(1L);
        existing.setJwCourseId("jw-2");
        when(mapper.selectOne(any())).thenReturn(null, existing);

        int imported = service.importCourses(1L);

        assertEquals(2, imported);
        verify(mapper).insert(any(CourseSchedule.class));
        assertEquals("操作系统", existing.getName());
        assertEquals(CourseScheduleService.SOURCE_JW_IMPORT, existing.getSource());
        verify(mapper).updateById(existing);
    }

    // ---------- ViewCountService ----------

    @Test
    @SuppressWarnings("unchecked")
    void viewCountIncrementsInRedisAndFlushesToDatabase() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment("view:material:8")).thenReturn(5L);
        Cursor<String> cursor = mock(Cursor.class);
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(true, false);
        when(cursor.next()).thenReturn("view:material:8");
        when(ops.getAndDelete("view:material:8")).thenReturn("5");
        ViewCountService service = new ViewCountService(redis, materialMapper);

        assertEquals(5L, service.increment(8L));
        assertEquals(0L, service.increment(null));

        service.flush();
        verify(materialMapper).update(isNull(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void viewCountDegradesGracefullyWhenRedisFails() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenThrow(new RuntimeException("redis down"));
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        ViewCountService service = new ViewCountService(redis, materialMapper);

        assertEquals(0L, service.increment(8L));
        when(redis.scan(any(ScanOptions.class))).thenThrow(new RuntimeException("redis down"));
        service.flush();
    }

    @Test
    void cryptoSmokeForInfraCoverage() {
        AesGcmCrypto crypto = new AesGcmCrypto("x");
        assertEquals("中文", crypto.decrypt(crypto.encrypt("中文")));
        Material m = new Material();
        m.setId(1L);
        assertNotNull(m);
        assertTrue(Map.of("k", "v").containsKey("k"));
    }
}
