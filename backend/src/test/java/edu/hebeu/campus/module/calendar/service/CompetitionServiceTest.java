package edu.hebeu.campus.module.calendar.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionTypeRequest;
import edu.hebeu.campus.module.calendar.entity.Competition;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.entity.CompetitionType;
import edu.hebeu.campus.module.calendar.mapper.CompetitionApplicationMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionTypeMapper;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompetitionServiceTest {

    private static final long REVIEWER_ID = 1L;
    private static final long APPLICANT_ID = 7L;
    private static final LocalDateTime START = LocalDateTime.of(2027, 3, 1, 9, 0);
    private static final LocalDateTime END = LocalDateTime.of(2027, 3, 2, 18, 0);

    private final CompetitionMapper competitionMapper = mock(CompetitionMapper.class);
    private final CompetitionTypeMapper typeMapper = mock(CompetitionTypeMapper.class);
    private final CompetitionApplicationMapper applicationMapper = mock(CompetitionApplicationMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final CompetitionService service = new CompetitionService(competitionMapper, typeMapper, applicationMapper, userMapper);

    private CompetitionType type;
    private CompetitionApplication pendingApplication;

    @BeforeEach
    void setUp() {
        type = new CompetitionType();
        type.setId(2L);
        type.setName("程序设计");
        type.setColor("#16a34a");
        when(typeMapper.selectById(2L)).thenReturn(type);

        pendingApplication = new CompetitionApplication();
        pendingApplication.setId(10L);
        pendingApplication.setTitle("蓝桥杯校内选拔");
        pendingApplication.setTypeId(2L);
        pendingApplication.setStartTime(START);
        pendingApplication.setEndTime(END);
        pendingApplication.setApplicantId(APPLICANT_ID);
        pendingApplication.setStatus(CompetitionService.APP_PENDING);

        doAnswer(invocation -> {
            Competition inserted = invocation.getArgument(0);
            inserted.setId(100L);
            return 1;
        }).when(competitionMapper).insert(any(Competition.class));
    }

    @Test
    void approveCreatesPublishedCompetitionAndMarksApplicationApproved() {
        when(applicationMapper.selectById(10L)).thenReturn(pendingApplication);

        Competition competition = service.approve(10L, REVIEWER_ID, "内容无误");

        assertNotNull(competition);
        assertEquals(100L, competition.getId());
        assertEquals(CompetitionService.SOURCE_USER, competition.getSource());
        assertEquals(CompetitionService.STATUS_PUBLISHED, competition.getStatus());
        assertEquals(APPLICANT_ID, competition.getSubmitterId());
        assertEquals(CompetitionService.APP_APPROVED, pendingApplication.getStatus());
        assertEquals(100L, pendingApplication.getCompetitionId());
        assertEquals(REVIEWER_ID, pendingApplication.getReviewerId());
        assertEquals("内容无误", pendingApplication.getReviewRemark());
        verify(applicationMapper).updateById(pendingApplication);
    }

    @Test
    void approveRejectsAlreadyProcessedApplication() {
        pendingApplication.setStatus(CompetitionService.APP_REJECTED);
        when(applicationMapper.selectById(10L)).thenReturn(pendingApplication);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.approve(10L, REVIEWER_ID, null));

        assertEquals(ErrorCode.ILLEGAL_STATE, ex.getErrorCode());
        verify(competitionMapper, never()).insert(any(Competition.class));
    }

    @Test
    void rejectMarksApplicationRejected() {
        when(applicationMapper.selectById(10L)).thenReturn(pendingApplication);

        service.reject(10L, REVIEWER_ID, "时间不准确");

        assertEquals(CompetitionService.APP_REJECTED, pendingApplication.getStatus());
        assertEquals("时间不准确", pendingApplication.getReviewRemark());
        verify(competitionMapper, never()).insert(any(Competition.class));
    }

    @Test
    void submitApplicationStartsPending() {
        CompetitionRequest request = new CompetitionRequest("蓝桥杯校内选拔", 2L, "简介", START, END, "线上", "https://example.com");
        when(applicationMapper.insert(any(CompetitionApplication.class))).thenReturn(1);

        CompetitionApplication application = service.submitApplication(APPLICANT_ID, request);

        assertEquals(CompetitionService.APP_PENDING, application.getStatus());
        assertEquals(APPLICANT_ID, application.getApplicantId());
        verify(applicationMapper).insert(any(CompetitionApplication.class));
    }

    @Test
    void submitApplicationRejectsEndNotAfterStart() {
        CompetitionRequest request = new CompetitionRequest("x", 2L, null, END, START, null, null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitApplication(APPLICANT_ID, request));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    @Test
    void createTypeRejectsDuplicateName() {
        when(typeMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createType(new CompetitionTypeRequest("程序设计", "#16a34a", 1, true)));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(typeMapper, never()).insert(any(CompetitionType.class));
    }

    @Test
    void deleteTypeRejectedWhenCompetitionsExist() {
        when(competitionMapper.selectCount(any())).thenReturn(3L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteType(2L));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(typeMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void listPublishedMapsTypeInfo() {
        Competition competition = new Competition();
        competition.setId(1L);
        competition.setTitle("数学建模校赛");
        competition.setTypeId(2L);
        competition.setStatus(CompetitionService.STATUS_PUBLISHED);
        competition.setStartTime(START);
        competition.setEndTime(END);
        when(competitionMapper.selectList(any())).thenReturn(List.of(competition));
        when(typeMapper.selectBatchIds(any())).thenReturn(List.of(type));

        var views = service.listPublished(null, null, null);

        assertEquals(1, views.size());
        assertEquals("程序设计", views.get(0).typeName());
        assertEquals("#16a34a", views.get(0).typeColor());
    }
}
