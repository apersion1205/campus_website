package edu.hebeu.campus.module.calendar.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.ApplicationView;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionTypeRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionView;
import edu.hebeu.campus.module.calendar.entity.Competition;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.entity.CompetitionType;
import edu.hebeu.campus.module.calendar.mapper.CompetitionApplicationMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionTypeMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompetitionManageTest {

    private static final LocalDateTime START = LocalDateTime.of(2027, 3, 1, 9, 0);
    private static final LocalDateTime END = LocalDateTime.of(2027, 3, 2, 18, 0);

    private final CompetitionMapper competitionMapper = mock(CompetitionMapper.class);
    private final CompetitionTypeMapper typeMapper = mock(CompetitionTypeMapper.class);
    private final CompetitionApplicationMapper applicationMapper = mock(CompetitionApplicationMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final CompetitionService service = new CompetitionService(competitionMapper, typeMapper, applicationMapper, userMapper);

    private CompetitionType type;

    @BeforeEach
    void setUp() {
        type = new CompetitionType();
        type.setId(2L);
        type.setName("程序设计");
        type.setColor("#16a34a");
        type.setEnabled(1);
        when(typeMapper.selectById(2L)).thenReturn(type);
    }

    private CompetitionRequest request() {
        return new CompetitionRequest(" 蓝桥杯校内选拔 ", 2L, "简介", START, END, "线上", " https://example.com ");
    }

    @Test
    void typeManagementCrudAndDefaults() {
        when(typeMapper.selectCount(any())).thenReturn(0L);
        CompetitionType created = service.createType(new CompetitionTypeRequest(" 程序设计 ", " #16a34a ", null, null));
        assertEquals("程序设计", created.getName());
        assertEquals(0, created.getSortOrder());
        assertEquals(1, created.getEnabled());
        verify(typeMapper).insert(created);

        CompetitionType existing = new CompetitionType();
        existing.setId(3L);
        existing.setName("数学建模");
        existing.setSortOrder(1);
        existing.setEnabled(1);
        when(typeMapper.selectById(3L)).thenReturn(existing);
        when(typeMapper.selectCount(any())).thenReturn(1L);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.updateType(3L, new CompetitionTypeRequest("程序设计", null, null, null))).getErrorCode());

        when(typeMapper.selectCount(any())).thenReturn(0L);
        CompetitionType updated = service.updateType(3L, new CompetitionTypeRequest(" 数学建模竞赛 ", "", 5, false));
        assertEquals("数学建模竞赛", updated.getName());
        assertNull(updated.getColor());
        assertEquals(5, updated.getSortOrder());
        assertEquals(0, updated.getEnabled());

        when(competitionMapper.selectCount(any())).thenReturn(0L);
        service.deleteType(3L);
        verify(typeMapper).deleteById(3L);

        when(typeMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class, () -> service.deleteType(404L)).getErrorCode());
        when(typeMapper.selectList(any())).thenReturn(List.of(type));
        assertEquals(1, service.listTypes(true).size());
        assertEquals(1, service.listTypes(false).size());
    }

    @Test
    void createUpdateDeleteCompetition() {
        Competition created = service.create(request());
        assertEquals("蓝桥杯校内选拔", created.getTitle());
        assertEquals("https://example.com", created.getRegisterUrl());
        assertEquals(CompetitionService.SOURCE_ADMIN, created.getSource());
        assertEquals(CompetitionService.STATUS_PUBLISHED, created.getStatus());
        verify(competitionMapper).insert(created);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.create(new CompetitionRequest("x", 2L, null, END, START, null, null))).getErrorCode());
        when(typeMapper.selectById(99L)).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.create(new CompetitionRequest("x", 99L, null, START, END, null, null))).getErrorCode());

        Competition existing = new Competition();
        existing.setId(1L);
        when(competitionMapper.selectById(1L)).thenReturn(existing);
        Competition updated = service.update(1L, request());
        assertEquals("蓝桥杯校内选拔", updated.getTitle());
        verify(competitionMapper).updateById(existing);

        service.delete(1L);
        verify(competitionMapper).deleteById(1L);
        when(competitionMapper.selectById(2L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(2L, request())).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(2L)).getErrorCode());
    }

    @Test
    void publishedAndAllListMapTypeInfoAndUncategorized() {
        Competition withType = new Competition();
        withType.setId(1L);
        withType.setTitle("A");
        withType.setTypeId(2L);
        withType.setStartTime(START);
        withType.setEndTime(END);
        Competition noType = new Competition();
        noType.setId(2L);
        noType.setTitle("B");
        noType.setTypeId(99L);
        noType.setStartTime(START);
        noType.setEndTime(END);
        when(competitionMapper.selectList(any())).thenReturn(List.of(withType, noType));
        when(typeMapper.selectBatchIds(any())).thenReturn(List.of(type));

        List<CompetitionView> views = service.listPublished(START, END, 2L);

        assertEquals(2, views.size());
        assertEquals("程序设计", views.get(0).typeName());
        assertEquals("未分类", views.get(1).typeName());
        assertEquals(2, service.listAll().size());
    }

    @Test
    void submitApplicationValidatesAndListsWithApplicantNickname() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.submitApplication(7L, new CompetitionRequest("x", 2L, null, END, START, null, null))).getErrorCode());
        when(typeMapper.selectById(99L)).thenReturn(null);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.submitApplication(7L, new CompetitionRequest("x", 99L, null, START, END, null, null))).getErrorCode());
        // registerUrl 由 DTO 校验协议，服务层负责 trim/blank -> null
        CompetitionApplication application = service.submitApplication(7L, new CompetitionRequest(" 申请 ", 2L, "简介", START, END, null, "  "));
        assertEquals("申请", application.getTitle());
        assertNull(application.getRegisterUrl());
        assertEquals(CompetitionService.APP_PENDING, application.getStatus());
        assertEquals(7L, application.getApplicantId());

        when(applicationMapper.selectList(any())).thenReturn(List.of(application));
        when(typeMapper.selectBatchIds(any())).thenReturn(List.of(type));
        SysUser user = new SysUser();
        user.setId(7L);
        user.setNickname("小明");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        List<ApplicationView> views = service.listApplications("PENDING");
        assertEquals(1, views.size());
        assertEquals("程序设计", views.get(0).typeName());
        assertEquals("小明", views.get(0).applicantNickname());
        assertEquals(1, service.listMyApplications(7L).size());
    }

    @Test
    void approveAndRejectMissingOrProcessedApplication() {
        when(applicationMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.approve(404L, 1L, null)).getErrorCode());

        CompetitionApplication processed = new CompetitionApplication();
        processed.setId(5L);
        processed.setStatus(CompetitionService.APP_REJECTED);
        when(applicationMapper.selectById(5L)).thenReturn(processed);
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.approve(5L, 1L, null)).getErrorCode());
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.reject(5L, 1L, null)).getErrorCode());
        verify(competitionMapper, never()).insert(any(Competition.class));

        CompetitionApplication pending = new CompetitionApplication();
        pending.setId(6L);
        pending.setTitle("待审申请");
        pending.setTypeId(2L);
        pending.setStartTime(START);
        pending.setEndTime(END);
        pending.setApplicantId(7L);
        pending.setStatus(CompetitionService.APP_PENDING);
        when(applicationMapper.selectById(6L)).thenReturn(pending);

        service.reject(6L, 1L, "信息不完整");
        assertEquals(CompetitionService.APP_REJECTED, pending.getStatus());
        assertEquals("信息不完整", pending.getReviewRemark());
        assertTrue(pending.getReviewedAt() != null);
        verify(applicationMapper).updateById(pending);
    }
}
