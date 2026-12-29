package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.LikeResult;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialDetail;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.entity.MaterialCommentLike;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.mapper.MaterialAttachmentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentLikeMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialLikeMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.mapper.MaterialRatingMapper;
import edu.hebeu.campus.module.library.storage.FileStorageService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaterialInteractionTest {

    private final MaterialMapper materialMapper = mock(MaterialMapper.class);
    private final MaterialAttachmentMapper attachmentMapper = mock(MaterialAttachmentMapper.class);
    private final MaterialRatingMapper ratingMapper = mock(MaterialRatingMapper.class);
    private final MaterialCommentMapper commentMapper = mock(MaterialCommentMapper.class);
    private final FileObjectMapper fileObjectMapper = mock(FileObjectMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final ViewCountService viewCountService = mock(ViewCountService.class);
    private final MaterialLikeMapper materialLikeMapper = mock(MaterialLikeMapper.class);
    private final MaterialCommentLikeMapper commentLikeMapper = mock(MaterialCommentLikeMapper.class);
    private final MaterialService service = new MaterialService(materialMapper, attachmentMapper, ratingMapper,
            commentMapper, fileObjectMapper, userMapper, courseService, fileStorageService, viewCountService,
            materialLikeMapper, commentLikeMapper);

    private Material approvedMaterial() {
        Material m = new Material();
        m.setId(1L);
        m.setTitle("资料");
        m.setStatus(MaterialService.STATUS_APPROVED);
        m.setUploaderId(7L);
        m.setLikeCount(3);
        m.setRatingAvg(new BigDecimal("4.50"));
        m.setRatingCount(2);
        m.setCommentCount(2);
        m.setContentMd("正文");
        m.setUpdatedAt(LocalDateTime.now());
        return m;
    }

    @BeforeEach
    void setUp() {
        when(attachmentMapper.selectList(any())).thenReturn(List.of());
        when(viewCountService.increment(1L)).thenReturn(0L);
    }

    @Test
    void toggleLikeSwitchesIdempotentlyAndSyncsCount() {
        when(materialMapper.selectById(1L)).thenReturn(approvedMaterial());
        when(materialLikeMapper.selectOne(any())).thenReturn(null);
        when(materialLikeMapper.selectCount(any())).thenReturn(1L);

        LikeResult liked = service.toggleLike(5L, 1L);
        assertTrue(liked.liked());
        assertEquals(1L, liked.likeCount());
        verify(materialLikeMapper).insert(any(edu.hebeu.campus.module.library.entity.MaterialLike.class));
        verify(materialMapper).update(org.mockito.ArgumentMatchers.isNull(), any());

        edu.hebeu.campus.module.library.entity.MaterialLike existing = new edu.hebeu.campus.module.library.entity.MaterialLike();
        existing.setId(9L);
        when(materialLikeMapper.selectOne(any())).thenReturn(existing);
        when(materialLikeMapper.selectCount(any())).thenReturn(0L);
        LikeResult unliked = service.toggleLike(5L, 1L);
        assertFalse(unliked.liked());
        assertEquals(0L, unliked.likeCount());
        verify(materialLikeMapper).deleteById(9L);
    }

    @Test
    void toggleLikeRejectsMissingMaterial() {
        when(materialMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.toggleLike(5L, 404L)).getErrorCode());
    }

    @Test
    void detailIncludesLikeStateAndCommentReplyInfo() {
        when(materialMapper.selectById(1L)).thenReturn(approvedMaterial());
        MaterialComment parent = new MaterialComment();
        parent.setId(10L);
        parent.setMaterialId(1L);
        parent.setUserId(6L);
        parent.setContent("父评论");
        parent.setStatus(CommentService.STATUS_APPROVED);
        parent.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        MaterialComment reply = new MaterialComment();
        reply.setId(11L);
        reply.setMaterialId(1L);
        reply.setUserId(5L);
        reply.setParentId(10L);
        reply.setContent("回复内容");
        reply.setStatus(CommentService.STATUS_APPROVED);
        reply.setLikeCount(2);
        reply.setCreatedAt(LocalDateTime.now());
        when(commentMapper.selectList(any())).thenReturn(List.of(parent, reply));
        when(commentMapper.selectBatchIds(any())).thenReturn(List.of(parent));
        SysUser uploader = new SysUser();
        uploader.setId(7L);
        uploader.setNickname("上传者");
        SysUser parentAuthor = new SysUser();
        parentAuthor.setId(6L);
        parentAuthor.setNickname("作者六");
        SysUser replyAuthor = new SysUser();
        replyAuthor.setId(5L);
        replyAuthor.setNickname("作者五");
        replyAuthor.setAvatarUrl("/a/5.png");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(uploader, parentAuthor, replyAuthor));
        when(materialLikeMapper.selectCount(any())).thenReturn(1L);
        MaterialCommentLike like = new MaterialCommentLike();
        like.setCommentId(11L);
        like.setUserId(5L);
        when(commentLikeMapper.selectList(any())).thenReturn(List.of(like));

        MaterialDetail detail = service.detail(1L, 5L, false);

        assertEquals(3, detail.likeCount());
        assertTrue(detail.liked());
        assertEquals(2, detail.comments().size());
        CommentView replyView = detail.comments().get(1);
        assertEquals(10L, replyView.parentId());
        assertEquals(6L, replyView.replyToUserId());
        assertEquals("作者六", replyView.replyToNickname());
        assertEquals("/a/5.png", replyView.avatarUrl());
        assertTrue(replyView.liked());
        assertTrue(replyView.mine());
        verify(materialLikeMapper).selectCount(any());
    }
}
