package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.BootstrapProperties;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.entity.SysUserRole;
import edu.hebeu.campus.module.system.mapper.SysPermissionMapper;
import edu.hebeu.campus.module.system.mapper.SysRoleMapper;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import edu.hebeu.campus.module.system.mapper.SysUserRoleMapper;
import edu.hebeu.campus.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 站内用户账号与角色权限的读取、创建与加载。
 */
@Service
public class UserAccountService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";
    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final BootstrapProperties bootstrapProperties;

    public UserAccountService(SysUserMapper userMapper,
                              SysRoleMapper roleMapper,
                              SysPermissionMapper permissionMapper,
                              SysUserRoleMapper userRoleMapper,
                              BootstrapProperties bootstrapProperties) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
        this.userRoleMapper = userRoleMapper;
        this.bootstrapProperties = bootstrapProperties;
    }

    public SysUser findByStudentNo(String studentNo) {
        return userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStudentNo, studentNo));
    }

    public SysUser findByQq(String qq) {
        if (qq == null || qq.isBlank()) {
            return null;
        }
        return userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getQq, qq.trim())
                .last("LIMIT 1"));
    }

    /**
     * 从正方教务学籍信息同步姓名、学院、专业到站内用户资料（仅覆盖非空字段）。
     */
    public void syncStudentProfile(Long userId, String realName, String college, String major) {
        boolean hasRealName = realName != null && !realName.isBlank();
        boolean hasCollege = college != null && !college.isBlank();
        boolean hasMajor = major != null && !major.isBlank();
        if (!hasRealName && !hasCollege && !hasMajor) {
            return;
        }
        var update = Wrappers.<SysUser>lambdaUpdate().eq(SysUser::getId, userId);
        if (hasRealName) {
            update.set(SysUser::getRealName, realName.trim());
        }
        if (hasCollege) {
            update.set(SysUser::getCollege, college.trim());
        }
        if (hasMajor) {
            update.set(SysUser::getMajor, major.trim());
        }
        userMapper.update(null, update);
    }

    /**
     * 统一身份认证通过后调用：按学号查找用户，不存在则自动创建并授予 USER 角色；
     * 学号与配置的引导管理员学号一致时额外授予 ADMIN 角色；同时刷新最近登录时间。
     */
    @Transactional
    public SysUser findOrCreateFromSso(String studentNo, String realName, String college, String major) {
        SysUser existing = findByStudentNo(studentNo);
        if (existing != null) {
            existing.setLastLoginAt(LocalDateTime.now());
            if (realName != null && !realName.isBlank()) {
                existing.setRealName(realName);
            }
            userMapper.updateById(existing);
            grantBootstrapAdminIfNeeded(existing);
            return existing;
        }

        SysUser user = new SysUser();
        user.setStudentNo(studentNo);
        user.setRealName(realName);
        user.setCollege(college);
        user.setMajor(major);
        user.setNickname(defaultNickname(studentNo));
        user.setStatus(STATUS_ACTIVE);
        user.setLastLoginAt(LocalDateTime.now());
        userMapper.insert(user);

        grantRole(user.getId(), ROLE_USER);
        grantBootstrapAdminIfNeeded(user);
        return user;
    }

    public LoginUser loadLoginUser(Long userId) {
        List<String> roles = roleMapper.selectRoleCodesByUserId(userId);
        List<String> permissions = permissionMapper.selectPermissionCodesByUserId(userId);
        return new LoginUser(userId, roles, permissions);
    }

    public SysUser requireActiveUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在或已删除");
        }
        if (!STATUS_ACTIVE.equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        return user;
    }

    @Transactional
    public void grantRole(Long userId, String roleCode) {
        Long roleId = roleMapper.selectIdByCode(roleCode);
        if (roleId == null) {
            throw new IllegalStateException("角色不存在: " + roleCode);
        }
        Long count = userRoleMapper.selectCount(Wrappers.<SysUserRole>lambdaQuery()
                .eq(SysUserRole::getUserId, userId)
                .eq(SysUserRole::getRoleId, roleId));
        if (count != null && count > 0) {
            return;
        }
        SysUserRole relation = new SysUserRole();
        relation.setUserId(userId);
        relation.setRoleId(roleId);
        userRoleMapper.insert(relation);
    }

    private void grantBootstrapAdminIfNeeded(SysUser user) {
        String adminStudentNo = bootstrapProperties.adminStudentNo();
        if (adminStudentNo != null && !adminStudentNo.isBlank()
                && Objects.equals(adminStudentNo.trim(), user.getStudentNo())) {
            grantRole(user.getId(), ROLE_ADMIN);
        }
    }

    private String defaultNickname(String studentNo) {
        String suffix = studentNo.length() >= 4 ? studentNo.substring(studentNo.length() - 4) : studentNo;
        return "同学" + suffix;
    }
}
