package edu.hebeu.campus.module.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.ProfileUpdateRequest;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 个人资料：昵称、头像、QQ 号与个性签名。
 */
@Service
public class ProfileService {

    public static final long MAX_AVATAR_SIZE = 5L * 1024 * 1024;

    private final SysUserMapper userMapper;
    private final StoredFileService storedFileService;
    private final SensitiveWordService sensitiveWordService;
    private final AuthService authService;

    public ProfileService(SysUserMapper userMapper,
                          StoredFileService storedFileService,
                          SensitiveWordService sensitiveWordService,
                          AuthService authService) {
        this.userMapper = userMapper;
        this.storedFileService = storedFileService;
        this.sensitiveWordService = sensitiveWordService;
        this.authService = authService;
    }

    public UserMeResponse updateProfile(Long userId, ProfileUpdateRequest request) {
        if (userMapper.selectById(userId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        String nickname = request.nickname() == null ? "" : request.nickname().trim();
        if (nickname.isEmpty() || nickname.length() > 32) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称不能为空且不超过 32 字");
        }
        String qq = request.qq() == null || request.qq().isBlank() ? null : request.qq().trim();
        if (qq != null && !qq.matches("[1-9][0-9]{4,10}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "QQ 号应为 5-11 位数字且不以 0 开头");
        }
        Long qqOwnerCount = qq == null ? 0L : userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getQq, qq)
                .ne(SysUser::getId, userId));
        if (qqOwnerCount != null && qqOwnerCount > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "该 QQ 号已被其他账号绑定");
        }
        String signature = request.signature() == null || request.signature().isBlank() ? null : request.signature().trim();
        if (signature != null && signature.length() > 200) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "个性签名不超过 200 字");
        }
        if (sensitiveWordService.contains(nickname) || (signature != null && sensitiveWordService.contains(signature))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称或个性签名包含敏感词，请修改");
        }
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getNickname, nickname)
                .set(SysUser::getQq, qq)
                .set(SysUser::getSignature, signature)
                .set(request.showCollegeMajor() != null, SysUser::getShowCollegeMajor,
                        Boolean.FALSE.equals(request.showCollegeMajor()) ? 0 : 1)
                .set(request.showActivity() != null, SysUser::getShowActivity,
                        Boolean.FALSE.equals(request.showActivity()) ? 0 : 1));
        return authService.me(userId);
    }

    public UserMeResponse updateAvatar(Long userId, MultipartFile file) {
        if (userMapper.selectById(userId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        FileObject stored = storedFileService.store(file, userId, "avatar", StoredFileService.IMAGE_EXT, MAX_AVATAR_SIZE);
        String avatarUrl = "/api/v1/public/files/" + stored.getId() + "/view";
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getAvatarUrl, avatarUrl));
        return authService.me(userId);
    }
}
