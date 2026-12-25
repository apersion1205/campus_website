package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import edu.hebeu.campus.config.BootstrapProperties;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.entity.SysUserRole;
import edu.hebeu.campus.module.system.mapper.SysPermissionMapper;
import edu.hebeu.campus.module.system.mapper.SysRoleMapper;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import edu.hebeu.campus.module.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountServiceTest {

    private static final String ADMIN_STUDENT_NO = "230210207";

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final SysPermissionMapper permissionMapper = mock(SysPermissionMapper.class);
    private final SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
    private final UserAccountService service = new UserAccountService(
            userMapper, roleMapper, permissionMapper, userRoleMapper, new BootstrapProperties(ADMIN_STUDENT_NO));

    @BeforeEach
    void setUp() {
        when(roleMapper.selectIdByCode("USER")).thenReturn(1L);
        when(roleMapper.selectIdByCode("ADMIN")).thenReturn(3L);
        when(userRoleMapper.selectCount(any())).thenReturn(0L);
        doAnswer(invocation -> {
            SysUser inserted = invocation.getArgument(0);
            inserted.setId(99L);
            return 1;
        }).when(userMapper).insert(any(SysUser.class));
    }

    @Test
    void firstSsoLoginCreatesUserWithUserRoleAndBootstrapAdminRole() {
        when(userMapper.selectOne(any())).thenReturn(null);

        SysUser user = service.findOrCreateFromSso(ADMIN_STUDENT_NO, "张三", "计算机科学与技术学院", "计算机科学与技术");

        assertEquals(99L, user.getId());
        assertEquals("同学0207", user.getNickname());
        assertEquals(UserAccountService.STATUS_ACTIVE, user.getStatus());
        verify(userMapper).insert(any(SysUser.class));
        verify(userRoleMapper, times(2)).insert(any(SysUserRole.class));
    }

    @Test
    void nonAdminStudentOnlyGetsUserRole() {
        when(userMapper.selectOne(any())).thenReturn(null);

        service.findOrCreateFromSso("230210999", "李四", null, null);

        verify(userRoleMapper, times(1)).insert(any(SysUserRole.class));
    }

    @Test
    void existingUserIsUpdatedNotDuplicated() {
        SysUser existing = new SysUser();
        existing.setId(5L);
        existing.setStudentNo("230210111");
        existing.setNickname("老用户");
        existing.setStatus(UserAccountService.STATUS_ACTIVE);
        when(userMapper.selectOne(any())).thenReturn(existing);

        SysUser result = service.findOrCreateFromSso("230210111", "李四", null, null);

        assertEquals(5L, result.getId());
        verify(userMapper, never()).insert(any(SysUser.class));
        verify(userMapper, times(1)).updateById(existing);
        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
    }

    @Test
    void loadLoginUserReadsRolesAndPermissions() {
        when(roleMapper.selectRoleCodesByUserId(7L)).thenReturn(List.of("ADMIN"));
        when(permissionMapper.selectPermissionCodesByUserId(7L)).thenReturn(List.of("material:review", "user:manage"));

        var loginUser = service.loadLoginUser(7L);

        assertEquals(7L, loginUser.id());
        assertEquals(List.of("ADMIN"), loginUser.roles());
        assertEquals(List.of("material:review", "user:manage"), loginUser.permissions());
    }

    @Test
    void grantRoleIsIdempotentWhenRelationExists() {
        when(userRoleMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        service.grantRole(7L, "USER");

        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
    }
}
