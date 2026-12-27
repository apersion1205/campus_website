package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommentServiceTest {

    private final MaterialCommentMapper commentMapper = mock(MaterialCommentMapper.class);
    private final MaterialMapper materialMapper = mock(MaterialMapper.class);
    private final SensitiveWordService sensitiveWordService = mock(SensitiveWordService.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final CommentService service = new CommentService(commentMapper, materialMapper, sensitiveWordService, userMapper);

    private Material approved;

    @BeforeEach
    void setUp() {
        approved = new Material();
        approved.setId(1L);
        approved.setStatus(MaterialService.STATUS_APPROVED);
        when(materialMapper.selectById(1L)).thenReturn(approved);
        doAnswer(inv -> {
            MaterialComment c = inv.getArgument(0);
            c.setId(50L);
            return 1;
        }).when(commentMapper).insert(any(MaterialComment.class));
    }

    @Test
    void addRejectsUnpublishedMaterialAndInvalidContent() {
        Material pending = new Material();
        pending.setId(2L);
        pending.setStatus(MaterialService.STATUS_PENDING);
        when(materialMapper.selectById(2L)).thenReturn(pending);

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.add(1L, 2L, "内容", null)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.add(1L, 1L, "  ", null)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.add(1L, 1L, "a".repeat(1001), null)).getErrorCode());
        verify(commentMapper, never()).insert(any(MaterialComment.class));
    }

    @Test
    void addCreatesPendingCommentAndFlagsSensitiveHit() {
        when(sensitiveWordService.contains(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);

        MaterialComment comment = service.add(1L, 1L, "  加微信  ", null);

        assertEquals(50L, comment.getId());
        assertEquals(CommentService.STATUS_PENDING, comment.getStatus());
        assertEquals(1, comment.getSensitiveHit());
        assertEquals("加微信", comment.getContent());
        assertEquals(1L, comment.getUserId());
        verify(materialMapper, never()).update(any(), any());
    }

    @Test
    void addPublishesNonSensitiveCommentImmediately() {
        when(sensitiveWordService.contains(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        SysUser user = new SysUser();
        user.setId(1L);
        user.setNickname("同学0207");
        when(userMapper.selectById(1L)).thenReturn(user);

        CommentView view = service.addView(1L, 1L, "写得很清楚", null);

        assertEquals(50L, view.id());
        assertEquals(CommentService.STATUS_APPROVED, view.status());
        assertEquals(0, view.sensitiveHit());
        assertEquals("同学0207", view.nickname());
        verify(materialMapper).update(isNull(), any());
    }

    @Test
    void addReplyValidatesParentOnSameMaterial() {
        MaterialComment parent = new MaterialComment();
        parent.setId(3L);
        parent.setMaterialId(9L);
        when(commentMapper.selectById(3L)).thenReturn(parent);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.add(1L, 1L, "回复", 3L)).getErrorCode());

        parent.setMaterialId(1L);
        MaterialComment reply = service.add(1L, 1L, "回复", 3L);
        assertEquals(3L, reply.getParentId());
    }

    @Test
    void approveOnlyPendingCommentAndIncrementsMaterialCount() {
        MaterialComment pending = new MaterialComment();
        pending.setId(4L);
        pending.setMaterialId(1L);
        pending.setStatus(CommentService.STATUS_PENDING);
        when(commentMapper.selectById(4L)).thenReturn(pending);

        service.approve(4L);

        assertEquals(CommentService.STATUS_APPROVED, pending.getStatus());
        verify(commentMapper).updateById(pending);
        verify(materialMapper).update(isNull(), any());

        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.approve(4L)).getErrorCode());
    }

    @Test
    void rejectOnlyPendingComment() {
        MaterialComment pending = new MaterialComment();
        pending.setId(4L);
        pending.setMaterialId(1L);
        pending.setStatus(CommentService.STATUS_PENDING);
        when(commentMapper.selectById(4L)).thenReturn(pending);

        service.reject(4L);
        assertEquals(CommentService.STATUS_REJECTED, pending.getStatus());
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.reject(4L)).getErrorCode());
    }

    @Test
    void hideDecrementsCountOnlyWhenCommentWasApproved() {
        MaterialComment approvedComment = new MaterialComment();
        approvedComment.setId(5L);
        approvedComment.setMaterialId(1L);
        approvedComment.setStatus(CommentService.STATUS_APPROVED);
        when(commentMapper.selectById(5L)).thenReturn(approvedComment);

        service.hide(5L);
        assertEquals(CommentService.STATUS_HIDDEN, approvedComment.getStatus());
        verify(materialMapper).update(isNull(), any());

        // 已隐藏再隐藏：幂等直接返回
        service.hide(5L);
        // pending 隐藏不扣减计数
        MaterialComment pending = new MaterialComment();
        pending.setId(6L);
        pending.setMaterialId(1L);
        pending.setStatus(CommentService.STATUS_PENDING);
        when(commentMapper.selectById(6L)).thenReturn(pending);
        service.hide(6L);
    }

    @Test
    void listForAdminMapsNicknameAndEmptyResult() {
        when(commentMapper.selectList(any())).thenReturn(List.of());
        assertEquals(0, service.listForAdmin("PENDING").size());

        MaterialComment c = new MaterialComment();
        c.setId(7L);
        c.setUserId(2L);
        c.setParentId(null);
        c.setContent("内容");
        c.setStatus(CommentService.STATUS_PENDING);
        c.setSensitiveHit(1);
        when(commentMapper.selectList(any())).thenReturn(List.of(c));
        SysUser user = new SysUser();
        user.setId(2L);
        user.setNickname("小明");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        List<CommentView> list = service.listForAdmin("PENDING");
        assertEquals(1, list.size());
        assertEquals("小明", list.get(0).nickname());
        assertEquals(1, list.get(0).sensitiveHit());
    }

    @Test
    void requireMissingCommentNotFound() {
        when(commentMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.approve(404L)).getErrorCode());
    }
}
