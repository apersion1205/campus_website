package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.OperationLogInterceptor;
import edu.hebeu.campus.module.auth.service.TokenStore;
import edu.hebeu.campus.module.calendar.mapper.CompetitionApplicationMapper;
import edu.hebeu.campus.module.community.mapper.HoleCommentMapper;
import edu.hebeu.campus.module.community.mapper.HolePostMapper;
import edu.hebeu.campus.module.library.mapper.FeedbackMapper;
import edu.hebeu.campus.module.library.mapper.LearningPlatformMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.mapper.NoticeMapper;
import edu.hebeu.campus.module.system.dto.AdminDtos.AdminUserView;
import edu.hebeu.campus.module.system.dto.AdminDtos.DashboardStats;
import edu.hebeu.campus.module.system.dto.AdminDtos.OperationLogView;
import edu.hebeu.campus.module.system.entity.SysOperationLog;
import edu.hebeu.campus.module.system.entity.SysRole;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.entity.SysUserRole;
import edu.hebeu.campus.module.system.mapper.SysOperationLogMapper;
import edu.hebeu.campus.module.system.mapper.SysRoleMapper;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import edu.hebeu.campus.module.system.mapper.SysUserRoleMapper;
import edu.hebeu.campus.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminServicesTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    // ---------- DashboardService ----------

    @Test
    void dashboardAggregatesPendingAndTotals() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        MaterialCommentMapper commentMapper = mock(MaterialCommentMapper.class);
        CompetitionApplicationMapper appMapper = mock(CompetitionApplicationMapper.class);
        NoticeMapper noticeMapper = mock(NoticeMapper.class);
        LearningPlatformMapper platformMapper = mock(LearningPlatformMapper.class);
        FeedbackMapper feedbackMapper = mock(FeedbackMapper.class);
        HolePostMapper postMapper = mock(HolePostMapper.class);
        HoleCommentMapper holeCommentMapper = mock(HoleCommentMapper.class);
        when(userMapper.selectCount(any())).thenReturn(3L, 100L);
        when(materialMapper.selectCount(any())).thenReturn(2L, 50L);
        when(commentMapper.selectCount(any())).thenReturn(4L);
        when(appMapper.selectCount(any())).thenReturn(1L);
        when(noticeMapper.selectCount(any())).thenReturn(5L, 40L);
        when(platformMapper.selectCount(any())).thenReturn(6L);
        when(feedbackMapper.selectCount(any())).thenReturn(7L, 30L);
        when(postMapper.selectCount(any())).thenReturn(8L, 60L);
        when(holeCommentMapper.selectCount(any())).thenReturn(9L);
        DashboardService service = new DashboardService(userMapper, materialMapper, commentMapper, appMapper,
                noticeMapper, platformMapper, feedbackMapper, postMapper, holeCommentMapper);

        DashboardStats stats = service.stats();

        assertEquals(100L, stats.userCount());
        assertEquals(3L, stats.todayNewUsers());
        assertEquals(2L, stats.pendingMaterials());
        assertEquals(4L, stats.pendingComments());
        assertEquals(1L, stats.pendingCompetitionApplications());
        assertEquals(5L, stats.pendingNotices());
        assertEquals(6L, stats.pendingPlatforms());
        assertEquals(7L, stats.pendingFeedback());
        assertEquals(8L, stats.pendingHoles());
        assertEquals(9L, stats.pendingHoleComments());
        assertEquals(50L, stats.totalMaterials());
        assertEquals(60L, stats.totalHoles());
        assertEquals(40L, stats.totalNotices());
        assertEquals(30L, stats.totalFeedback());
    }

    @Test
    void dashboardTreatsNullCountsAsZero() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        MaterialCommentMapper commentMapper = mock(MaterialCommentMapper.class);
        CompetitionApplicationMapper appMapper = mock(CompetitionApplicationMapper.class);
        NoticeMapper noticeMapper = mock(NoticeMapper.class);
        LearningPlatformMapper platformMapper = mock(LearningPlatformMapper.class);
        FeedbackMapper feedbackMapper = mock(FeedbackMapper.class);
        HolePostMapper postMapper = mock(HolePostMapper.class);
        HoleCommentMapper holeCommentMapper = mock(HoleCommentMapper.class);
        DashboardService service = new DashboardService(userMapper, materialMapper, commentMapper, appMapper,
                noticeMapper, platformMapper, feedbackMapper, postMapper, holeCommentMapper);

        DashboardStats stats = service.stats();

        assertEquals(0L, stats.userCount());
        assertEquals(0L, stats.pendingHoles());
    }

    // ---------- AdminUserService ----------

    private SysUser sysUser(Long id, String studentNo, String nickname, String status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setStudentNo(studentNo);
        u.setNickname(nickname);
        u.setStatus(status);
        return u;
    }

    @Test
    void userListMapsRolesAndPagination() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        SysRoleMapper roleMapper = mock(SysRoleMapper.class);
        SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
        TokenStore tokenStore = mock(TokenStore.class);
        AdminUserService service = new AdminUserService(userMapper, roleMapper, userRoleMapper, tokenStore);

        SysUser user = sysUser(5L, "230210005", "同学0005", "ACTIVE");
        Page<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(user));
        page.setTotal(1);
        doReturn(page).when(userMapper).selectPage(any(), any());
        SysUserRole relation = new SysUserRole();
        relation.setUserId(5L);
        relation.setRoleId(2L);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(relation));
        SysRole role = new SysRole();
        role.setId(2L);
        role.setCode("USER");
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(role));

        var result = service.list("2302", "ACTIVE", 1, 10);

        assertEquals(1L, result.total());
        AdminUserView view = result.records().get(0);
        assertEquals("230210005", view.studentNo());
        assertEquals(List.of("USER"), view.roles());
    }

    @Test
    void updateStatusDisableRevokesTokensAndEnableRestores() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        SysRoleMapper roleMapper = mock(SysRoleMapper.class);
        SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
        TokenStore tokenStore = mock(TokenStore.class);
        AdminUserService service = new AdminUserService(userMapper, roleMapper, userRoleMapper, tokenStore);
        SysUser user = sysUser(5L, "230210005", "同学0005", "ACTIVE");
        when(userMapper.selectById(5L)).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateStatus(5L, 5L, "DISABLED")).getErrorCode());

        AdminUserView disabled = service.updateStatus(1L, 5L, "DISABLED");
        assertEquals("DISABLED", disabled.status());
        verify(tokenStore).disableUser(5L);
        verify(tokenStore).clearRefresh(5L);

        AdminUserView enabled = service.updateStatus(1L, 5L, "ACTIVE");
        assertEquals("ACTIVE", enabled.status());
        verify(tokenStore).enableUser(5L);

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.updateStatus(1L, 404L, "ACTIVE")).getErrorCode());
    }

    @Test
    void updateRolesReplacesRelationsAndValidates() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        SysRoleMapper roleMapper = mock(SysRoleMapper.class);
        SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
        TokenStore tokenStore = mock(TokenStore.class);
        AdminUserService service = new AdminUserService(userMapper, roleMapper, userRoleMapper, tokenStore);
        SysUser user = sysUser(5L, "230210005", "同学0005", "ACTIVE");
        when(userMapper.selectById(5L)).thenReturn(user);
        SysRole userRole = new SysRole();
        userRole.setId(1L);
        userRole.setCode("USER");
        SysRole adminRole = new SysRole();
        adminRole.setId(3L);
        adminRole.setCode("ADMIN");
        when(roleMapper.selectList(any())).thenReturn(List.of(userRole, adminRole));
        SysUserRole newRelation = new SysUserRole();
        newRelation.setUserId(5L);
        newRelation.setRoleId(3L);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(newRelation));
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(adminRole));

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateRoles(5L, 5L, List.of("USER"))).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateRoles(1L, 5L, List.of())).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateRoles(1L, 5L, List.of("USER", "GHOST"))).getErrorCode());
        verify(userRoleMapper, never()).delete(any());

        AdminUserView view = service.updateRoles(1L, 5L, List.of("ADMIN", " ADMIN ", ""));

        verify(userRoleMapper).delete(any());
        verify(userRoleMapper, times(1)).insert(any(SysUserRole.class));
        assertEquals(List.of("ADMIN"), view.roles());
    }

    @Test
    void resetNicknameValidatesAndUpdates() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        SysRoleMapper roleMapper = mock(SysRoleMapper.class);
        SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
        AdminUserService service = new AdminUserService(userMapper, roleMapper, userRoleMapper, mock(TokenStore.class));
        SysUser user = sysUser(5L, "230210005", "旧昵称", "ACTIVE");
        when(userMapper.selectById(5L)).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.resetNickname(5L, "   ")).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.resetNickname(5L, "a".repeat(65))).getErrorCode());

        AdminUserView view = service.resetNickname(5L, "  新昵称  ");
        assertEquals("新昵称", view.nickname());
        verify(userMapper).updateById(user);
    }

    // ---------- OperationLogService & Interceptor ----------

    @Test
    void operationLogRecordTruncatesAndSwallowsErrors() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        OperationLogService service = new OperationLogService(mapper, new com.fasterxml.jackson.databind.ObjectMapper());

        service.record(1L, "ADMIN", "POST /api/v1/admin/x", "x", "1", "d".repeat(2000), "127.0.0.1");
        verify(mapper).insert(any(SysOperationLog.class));

        doThrow(new RuntimeException("db down")).when(mapper).insert(any(SysOperationLog.class));
        service.record(1L, "ADMIN", "POST /api/v1/admin/x", "x", "1", null, "127.0.0.1");
    }

    @Test
    void operationLogListMapsPage() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        OperationLogService service = new OperationLogService(mapper, new com.fasterxml.jackson.databind.ObjectMapper());
        SysOperationLog entry = new SysOperationLog();
        entry.setId(9L);
        entry.setOperatorId(1L);
        entry.setOperatorName("ADMIN");
        entry.setAction("POST /api/v1/admin/holes/1/hide");
        entry.setTargetType("holes");
        entry.setTargetId("1");
        Page<SysOperationLog> page = new Page<>(1, 20);
        page.setRecords(List.of(entry));
        page.setTotal(1);
        doReturn(page).when(mapper).selectPage(any(), any());

        var result = service.list(1L, 1, 20);

        assertEquals(1L, result.total());
        OperationLogView view = result.records().get(0);
        assertEquals("ADMIN", view.operatorName());
        assertEquals("holes", view.targetType());
        assertEquals("1", view.targetId());
    }

    @Test
    void interceptorRecordsWriteOperationsOnly() {
        OperationLogService logService = mock(OperationLogService.class);
        OperationLogInterceptor interceptor = new OperationLogInterceptor(logService);
        LoginUser principal = new LoginUser(1L, List.of("ADMIN"), List.of("user:manage"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));

        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/api/v1/admin/holes/12/hide");
        post.addHeader("X-Forwarded-For", "203.0.113.5, 10.0.0.1");
        interceptor.preHandle(post, new MockHttpServletResponse(), new Object());
        interceptor.afterCompletion(post, new MockHttpServletResponse(), new Object(), null);
        verify(logService).record(eq(1L), eq("ADMIN"), eq("POST /api/v1/admin/holes/12/hide"), eq("holes"),
                eq("12"), contains("POST /api/v1/admin/holes/12/hide"), eq("203.0.113.5"));

        // GET 请求不记录
        MockHttpServletRequest get = new MockHttpServletRequest("GET", "/api/v1/admin/holes");
        interceptor.preHandle(get, new MockHttpServletResponse(), new Object());
        interceptor.afterCompletion(get, new MockHttpServletResponse(), new Object(), null);
        verify(logService, never()).record(eq(1L), anyString(), eq("GET /api/v1/admin/holes"), any(), any(), any(), any());

        // 未认证请求不记录
        SecurityContextHolder.clearContext();
        MockHttpServletRequest anon = new MockHttpServletRequest("DELETE", "/api/v1/admin/holes/1");
        interceptor.preHandle(anon, new MockHttpServletResponse(), new Object());
        interceptor.afterCompletion(anon, new MockHttpServletResponse(), new Object(), null);
        verify(logService, never()).record(isNull(), any(), eq("DELETE /api/v1/admin/holes/1"), any(), any(), any(), any());
    }
}
