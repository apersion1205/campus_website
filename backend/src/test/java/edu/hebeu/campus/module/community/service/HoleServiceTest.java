package edu.hebeu.campus.module.community.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.infra.RateLimitService;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentRequest;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleLikeResult;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HolePostView;
import edu.hebeu.campus.module.community.entity.HoleComment;
import edu.hebeu.campus.module.community.entity.HoleLike;
import edu.hebeu.campus.module.community.entity.HolePost;
import edu.hebeu.campus.module.community.mapper.HoleCommentMapper;
import edu.hebeu.campus.module.community.mapper.HoleLikeMapper;
import edu.hebeu.campus.module.community.mapper.HolePostMapper;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HoleServiceTest {

    private static final long USER = 1L;

    private final HolePostMapper postMapper = mock(HolePostMapper.class);
    private final HoleCommentMapper commentMapper = mock(HoleCommentMapper.class);
    private final HoleLikeMapper likeMapper = mock(HoleLikeMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SensitiveWordService sensitiveWordService = mock(SensitiveWordService.class);
    private final RateLimitService rateLimitService = mock(RateLimitService.class);
    private final StoredFileService storedFileService = mock(StoredFileService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HoleService service = new HoleService(postMapper, commentMapper, likeMapper, userMapper,
            sensitiveWordService, rateLimitService, storedFileService, objectMapper);

    private SysUser user;

    @BeforeEach
    void setUp() {
        user = new SysUser();
        user.setId(USER);
        user.setNickname("小明");
        user.setStudentNo("230210999");
        user.setStatus("ACTIVE");
        when(userMapper.selectById(USER)).thenReturn(user);
        when(rateLimitService.tryAcquire(anyString(), any(Duration.class))).thenReturn(true);
        when(likeMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            HolePost p = inv.getArgument(0);
            p.setId(10L);
            p.setCreatedAt(LocalDateTime.now());
            return 1;
        }).when(postMapper).insert(any(HolePost.class));
        doAnswer(inv -> {
            HoleComment c = inv.getArgument(0);
            c.setId(20L);
            c.setCreatedAt(LocalDateTime.now());
            return 1;
        }).when(commentMapper).insert(any(HoleComment.class));
    }

    // ---------- 发帖 ----------

    @Test
    void createPostWithoutSensitiveWordIsPublished() {
        HolePostView view = service.createPost(USER, "  期末加油  ", null);

        assertEquals(HoleService.STATUS_PUBLISHED, view.status());
        assertFalse(view.sensitiveHit());
        assertTrue(view.anonAlias().startsWith("匿名同学#"));
        assertEquals("期末加油", view.content());
        assertTrue(view.mine());
        verify(rateLimitService).tryAcquire(eq("hole:post:" + USER), eq(Duration.ofSeconds(60)));
    }

    @Test
    void createPostWithSensitiveWordGoesPending() {
        when(sensitiveWordService.contains("代考联系我")).thenReturn(true);

        HolePostView view = service.createPost(USER, "代考联系我", null);

        assertEquals(HoleService.STATUS_PENDING, view.status());
        assertTrue(view.sensitiveHit());
    }

    @Test
    void createPostRejectsBlankContent() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPost(USER, "   ", null));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(postMapper, never()).insert(any(HolePost.class));
        verify(rateLimitService, never()).tryAcquire(anyString(), any(Duration.class));
    }

    @Test
    void createPostRejectsMutedUser() {
        user.setMutedUntil(LocalDateTime.now().plusHours(1));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPost(USER, "你好", null));

        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("禁言"));
        verify(postMapper, never()).insert(any(HolePost.class));
    }

    @Test
    void createPostRejectsTooFrequentPosts() {
        when(rateLimitService.tryAcquire(anyString(), any(Duration.class))).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPost(USER, "你好", null));

        assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());
        verify(postMapper, never()).insert(any(HolePost.class));
    }

    // ---------- 点赞 ----------

    @Test
    void toggleLikeInsertsAndReturnsCount() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        when(likeMapper.selectOne(any())).thenReturn(null);
        when(likeMapper.selectCount(any())).thenReturn(1L);

        HoleLikeResult result = service.toggleLike(2L, 10L);

        assertTrue(result.liked());
        assertEquals(1, result.likeCount());
        verify(likeMapper).insert(any(HoleLike.class));
        verify(postMapper).update(isNull(), any());
    }

    @Test
    void toggleLikeRemovesExistingLike() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        HoleLike existing = new HoleLike();
        existing.setId(5L);
        existing.setPostId(10L);
        existing.setUserId(2L);
        when(likeMapper.selectOne(any())).thenReturn(existing);
        when(likeMapper.selectCount(any())).thenReturn(0L);

        HoleLikeResult result = service.toggleLike(2L, 10L);

        assertFalse(result.liked());
        assertEquals(0, result.likeCount());
        verify(likeMapper).deleteById(5L);
        verify(likeMapper, never()).insert(any(HoleLike.class));
    }

    @Test
    void toggleLikeOnHiddenPostNotFound() {
        HolePost hidden = publishedPost(10L, USER);
        hidden.setStatus(HoleService.STATUS_HIDDEN);
        when(postMapper.selectById(10L)).thenReturn(hidden);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.toggleLike(2L, 10L));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    // ---------- 评论 ----------

    @Test
    void addCommentPublishedUpdatesCommentCount() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        when(commentMapper.selectCount(any())).thenReturn(1L);

        HoleCommentView view = service.addComment(USER, 10L, new HoleCommentRequest("说得好", null));

        assertEquals(HoleService.STATUS_PUBLISHED, view.status());
        assertTrue(view.mine());
        assertNotNull(view.anonAlias());
        verify(postMapper).update(isNull(), any());
    }

    @Test
    void addCommentWithSensitiveWordIsPendingAndDoesNotCount() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        when(sensitiveWordService.contains("加微信")).thenReturn(true);

        HoleCommentView view = service.addComment(USER, 10L, new HoleCommentRequest("加微信", null));

        assertEquals(HoleService.STATUS_PENDING, view.status());
        verify(commentMapper, never()).selectCount(any());
        verify(postMapper, never()).update(isNull(), any());
    }

    @Test
    void addReplyToCommentFromAnotherPostRejected() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        HoleComment parent = new HoleComment();
        parent.setId(30L);
        parent.setPostId(99L);
        parent.setStatus(HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectById(30L)).thenReturn(parent);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.addComment(USER, 10L, new HoleCommentRequest("回复", 30L)));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(commentMapper, never()).insert(any(HoleComment.class));
    }

    @Test
    void addCommentRejectsTooFrequentComments() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));
        when(rateLimitService.tryAcquire(anyString(), any(Duration.class))).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.addComment(USER, 10L, new HoleCommentRequest("评论", null)));

        assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());
        verify(commentMapper, never()).insert(any(HoleComment.class));
    }

    // ---------- 删除 ----------

    @Test
    void deleteOwnPostForbiddenForOtherUser() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, 99L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteOwnPost(USER, 10L));

        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        verify(postMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteOwnPostDeletesLogically() {
        when(postMapper.selectById(10L)).thenReturn(publishedPost(10L, USER));

        service.deleteOwnPost(USER, 10L);

        verify(postMapper).deleteById(10L);
    }

    @Test
    void deleteOwnCommentSyncsCommentCount() {
        HoleComment comment = new HoleComment();
        comment.setId(20L);
        comment.setPostId(10L);
        comment.setAuthorId(USER);
        comment.setStatus(HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectById(20L)).thenReturn(comment);
        when(commentMapper.selectCount(any())).thenReturn(0L);

        service.deleteOwnComment(USER, 20L);

        verify(commentMapper).deleteById(20L);
        verify(postMapper).update(isNull(), any());
    }

    // ---------- 管理端 ----------

    @Test
    void adminApproveOnlyPendingPost() {
        HolePost post = publishedPost(10L, USER);
        post.setStatus(HoleService.STATUS_PENDING);
        when(postMapper.selectById(10L)).thenReturn(post);

        service.adminApprovePost(10L);
        assertEquals(HoleService.STATUS_PUBLISHED, post.getStatus());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.adminApprovePost(10L));
        assertEquals(ErrorCode.ILLEGAL_STATE, ex.getErrorCode());
    }

    @Test
    void adminHideAndRestorePost() {
        HolePost post = publishedPost(10L, USER);
        when(postMapper.selectById(10L)).thenReturn(post);

        service.adminHidePost(10L);
        assertEquals(HoleService.STATUS_HIDDEN, post.getStatus());

        service.adminRestorePost(10L);
        assertEquals(HoleService.STATUS_PUBLISHED, post.getStatus());
    }

    @Test
    void adminHideCommentSyncsCommentCount() {
        HoleComment comment = new HoleComment();
        comment.setId(20L);
        comment.setPostId(10L);
        comment.setAuthorId(USER);
        comment.setStatus(HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectById(20L)).thenReturn(comment);
        when(commentMapper.selectCount(any())).thenReturn(0L);

        service.adminHideComment(20L);

        assertEquals(HoleService.STATUS_HIDDEN, comment.getStatus());
        verify(commentMapper).updateById(comment);
        verify(postMapper).update(isNull(), any());
    }

    @Test
    void muteUserSetsMutedUntil() {
        LocalDateTime before = LocalDateTime.now();

        var result = service.muteUser(USER, 60);

        assertEquals(USER, result.userId());
        assertTrue(result.mutedUntil().isAfter(before.plusMinutes(59)));
        verify(userMapper).update(isNull(), any());
    }

    @Test
    void muteMissingUserNotFound() {
        when(userMapper.selectById(404L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.muteUser(404L, 10));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    private HolePost publishedPost(Long id, Long authorId) {
        HolePost p = new HolePost();
        p.setId(id);
        p.setAuthorId(authorId);
        p.setAnonAlias("匿名同学#4821");
        p.setContent("内容");
        p.setLikeCount(0);
        p.setCommentCount(0);
        p.setStatus(HoleService.STATUS_PUBLISHED);
        p.setSensitiveHit(0);
        p.setCreatedAt(LocalDateTime.now());
        return p;
    }
}
