package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.ProfileUpdateRequest;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileServiceTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final StoredFileService storedFileService = mock(StoredFileService.class);
    private final SensitiveWordService sensitiveWordService = mock(SensitiveWordService.class);
    private final AuthService authService = mock(AuthService.class);
    private final ProfileService service = new ProfileService(userMapper, storedFileService, sensitiveWordService, authService);

    private SysUser user;
    private UserMeResponse me;

    @BeforeEach
    void setUp() {
        edu.hebeu.campus.support.TableInfoTestSupport.init(SysUser.class);
        user = new SysUser();
        user.setId(7L);
        user.setNickname("同学0207");
        when(userMapper.selectById(7L)).thenReturn(user);
        me = new UserMeResponse(7L, "230210207", "新昵称", null, null, null, null, "123456789", "签名",
                true, true, List.of("USER"), List.of());
        when(authService.me(7L)).thenReturn(me);
    }

    @Test
    void updateProfileNormalizesAndPersists() {
        UserMeResponse result = service.updateProfile(7L,
                new ProfileUpdateRequest("  新昵称  ", " 123456789 ", "  签名  "));

        assertEquals(me, result);
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SysUser>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().contains("nickname"));
        assertTrue(captor.getValue().getSqlSet().contains("qq"));
        assertTrue(captor.getValue().getSqlSet().contains("signature"));
    }

    @Test
    void updateProfileRejectsInvalidInputs() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("  ", null, null))).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("昵称", "abc", null))).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("昵称", "012345", null))).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("昵称", "123456789012", null))).getErrorCode());
        when(sensitiveWordService.contains(anyString())).thenReturn(true);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("加微信领取", null, null))).getErrorCode());
        when(userMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.updateProfile(404L, new ProfileUpdateRequest("昵称", null, null))).getErrorCode());
    }

    @Test
    void updateProfileRejectsQqBoundToAnotherAccount() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.updateProfile(7L, new ProfileUpdateRequest("昵称", "123456789", null))).getErrorCode());
        verify(userMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void uploadAvatarStoresFileAndUpdatesUrl() {
        MultipartFile file = mock(MultipartFile.class);
        FileObject stored = new FileObject();
        stored.setId(88L);
        when(storedFileService.store(eq(file), eq(7L), eq("avatar"),
                eq(StoredFileService.IMAGE_EXT), anyLong())).thenReturn(stored);

        UserMeResponse result = service.updateAvatar(7L, file);

        assertEquals(me, result);
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SysUser>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().contains("avatar_url"));
        assertTrue(captor.getValue().getParamNameValuePairs().containsValue("/api/v1/public/files/88/view"));
    }
}
