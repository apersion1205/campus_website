package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.service.TokenStore;
import edu.hebeu.campus.module.system.dto.AdminDtos.AdminUserView;
import edu.hebeu.campus.module.system.entity.SysRole;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.entity.SysUserRole;
import edu.hebeu.campus.module.system.mapper.SysRoleMapper;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import edu.hebeu.campus.module.system.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 后台用户管理：用户列表、启用/禁用（禁用后已签发的 Access/Refresh Token 立即失效）、角色分配、重置昵称。
 */
@Service
public class AdminUserService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final TokenStore tokenStore;

    public AdminUserService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                            SysUserRoleMapper userRoleMapper, TokenStore tokenStore) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.tokenStore = tokenStore;
    }

    public PageResult<AdminUserView> list(String keyword, String status, long page, long size) {
        Page<SysUser> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<SysUser> query = Wrappers.<SysUser>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.and(w -> w.like(SysUser::getStudentNo, kw).or().like(SysUser::getNickname, kw)
                    .or().like(SysUser::getRealName, kw));
        }
        if (status != null && !status.isBlank()) {
            query.eq(SysUser::getStatus, status);
        }
        query.orderByDesc(SysUser::getCreatedAt, SysUser::getId);
        IPage<SysUser> result = userMapper.selectPage(pageParam, query);
        return new PageResult<>(toViews(result.getRecords()), result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Transactional
    public AdminUserView updateStatus(Long operatorId, Long userId, String status) {
        if (Objects.equals(operatorId, userId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不能修改自己的账号状态");
        }
        SysUser user = requireUser(userId);
        if (!UserAccountService.STATUS_ACTIVE.equals(status) && !UserAccountService.STATUS_DISABLED.equals(status)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "状态只能是 ACTIVE 或 DISABLED");
        }
        user.setStatus(status);
        userMapper.updateById(user);
        if (UserAccountService.STATUS_DISABLED.equals(status)) {
            // 禁用后：Redis 标记该用户 + 清除 Refresh Token，已签发的 Access Token 校验即时失败
            tokenStore.disableUser(userId);
            tokenStore.clearRefresh(userId);
        } else {
            tokenStore.enableUser(userId);
        }
        return toViews(List.of(user)).get(0);
    }

    @Transactional
    public AdminUserView updateRoles(Long operatorId, Long userId, List<String> roleCodes) {
        if (Objects.equals(operatorId, userId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不能修改自己的角色");
        }
        SysUser user = requireUser(userId);
        List<String> requested = roleCodes == null ? List.of()
                : roleCodes.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        if (requested.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "至少选择一个角色");
        }
        Map<String, SysRole> allRoles = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()).stream()
                .collect(Collectors.toMap(SysRole::getCode, r -> r, (a, b) -> a));
        List<Long> roleIds = new ArrayList<>();
        for (String code : requested) {
            SysRole role = allRoles.get(code);
            if (role == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "角色不存在: " + code);
            }
            roleIds.add(role.getId());
        }
        userRoleMapper.delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, userId));
        for (Long roleId : roleIds) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(userId);
            relation.setRoleId(roleId);
            userRoleMapper.insert(relation);
        }
        return toViews(List.of(user)).get(0);
    }

    public AdminUserView resetNickname(Long userId, String nickname) {
        String value = nickname == null ? "" : nickname.trim();
        if (value.isEmpty() || value.length() > 64) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称不能为空且不超过 64 字");
        }
        SysUser user = requireUser(userId);
        user.setNickname(value);
        userMapper.updateById(user);
        return toViews(List.of(user)).get(0);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private List<AdminUserView> toViews(List<SysUser> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = users.stream().map(SysUser::getId).collect(Collectors.toSet());
        List<SysUserRole> relations = userRoleMapper.selectList(Wrappers.<SysUserRole>lambdaQuery()
                .in(SysUserRole::getUserId, userIds));
        Set<Long> roleIds = relations.stream().map(SysUserRole::getRoleId).collect(Collectors.toSet());
        Map<Long, String> roleCodeById = roleIds.isEmpty() ? Map.of()
                : roleMapper.selectBatchIds(roleIds).stream().collect(Collectors.toMap(SysRole::getId, SysRole::getCode, (a, b) -> a));
        Map<Long, List<String>> rolesByUser = new HashMap<>();
        for (SysUserRole relation : relations) {
            String code = roleCodeById.get(relation.getRoleId());
            if (code != null) {
                rolesByUser.computeIfAbsent(relation.getUserId(), k -> new ArrayList<>()).add(code);
            }
        }
        Map<Long, List<String>> finalRoles = rolesByUser;
        return users.stream().map(u -> new AdminUserView(u.getId(), u.getStudentNo(), u.getNickname(), u.getRealName(),
                u.getCollege(), u.getMajor(), u.getStatus(), u.getMutedUntil(), u.getLastLoginAt(), u.getCreatedAt(),
                finalRoles.getOrDefault(u.getId(), List.of()))).toList();
    }
}
