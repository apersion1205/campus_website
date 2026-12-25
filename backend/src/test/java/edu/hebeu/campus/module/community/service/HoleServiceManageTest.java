package edu.hebeu.campus.module.community.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.infra.RateLimitService;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHolePostView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentRequest;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleDetailView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HolePostView;
import edu.hebeu.campus.module.community.entity.HoleComment;
import edu.hebeu.campus.module.community.entity.HoleLike;
import edu.hebeu.campus.module.community.entity.HolePost;
import edu.hebeu.campus.module.community.mapper.HoleCommentMapper;
import edu.hebeu.campus.module.community.mapper.HoleLikeMapper;
import edu.hebeu.campus.module.community.mapper.HolePostMapper;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HoleService 补充测试：公开列表/详情、带图发帖、回复、后台列表/评论审核/删除。
 */
class HoleServiceManageTest {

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

    private SysUser author;

    @BeforeEach
    void setUp() {
        author = new SysUser();
        author.setId(1L);
        author.setNickname("小明");
        author.setStudentNo("230210999");
        author.setStatus("ACTIVE");
        when(userMapper.selectById(1L)).thenReturn(author);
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

    private HolePost post(Long id, Long authorId, String status, String images) {
        HolePost p = new HolePost();
        p.setId(id);
        p.setAuthorId(authorId);
        p.setAnonAlias("匿名同学#1234");
        p.setContent("内容");
        p.setImages(images);
        p.setLikeCount(2);
        p.setCommentCount(1);
        p.setStatus(status);
        p.setSensitiveHit(0);
        p.setCreatedAt(LocalDateTime.now());
        return p;
    }

    private HoleComment comment(Long id, Long postId, Long authorId, Long parentId, String status) {
        HoleComment c = new HoleComment();
        c.setId(id);
        c.setPostId(postId);
        c.setAuthorId(authorId);
        c.setAnonAlias("匿名同学#" + id);
        c.setContent("评论" + id);
        c.setParentId(parentId);
        c.setStatus(status);
        c.setSensitiveHit(0);
        c.setCreatedAt(LocalDateTime.now());
        return c;
    }

    @Test
    void listPublicMapsLikedMineAndImagesWithInvalidJsonFallback() {
        HolePost valid = post(1L, 1L, HoleService.STATUS_PUBLISHED,
                "[{\"fileId\":5,\"url\":\"/api/v1/public/files/5/view\"}]");
        HolePost invalid = post(2L, 2L, HoleService.STATUS_PUBLISHED, "not-json");
        Page<HolePost> page = new Page<>(1, 10);
        page.setRecords(List.of(valid, invalid));
        page.setTotal(2);
        doReturn(page).when(postMapper).selectPage(any(), any());
        HoleLike like = new HoleLike();
        like.setPostId(1L);
        like.setUserId(9L);
        when(likeMapper.selectList(any())).thenReturn(List.of(like));

        var result = service.listPublic(9L, "hot", 1, 10);

        assertEquals(2L, result.total());
        HolePostView first = result.records().get(0);
        assertTrue(first.liked());
        assertFalse(first.mine());
        assertEquals(List.of("/api/v1/public/files/5/view"), first.images());
        HolePostView second = result.records().get(1);
        assertFalse(second.liked());
        assertTrue(second.images().isEmpty());

        // 未登录（currentUserId=null）不查询点赞
        service.listPublic(null, "latest", 1, 10);
    }

    @Test
    void detailPublicMapsCommentsAndReplyAlias() {
        when(postMapper.selectById(1L)).thenReturn(post(1L, 1L, HoleService.STATUS_PUBLISHED, null));
        HoleComment c1 = comment(11L, 1L, 1L, null, HoleService.STATUS_PUBLISHED);
        HoleComment c2 = comment(12L, 1L, 2L, 11L, HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectList(any())).thenReturn(List.of(c1, c2));

        HoleDetailView detail = service.detailPublic(1L, 1L);

        assertEquals(2, detail.comments().size());
        assertEquals("匿名同学#11", detail.comments().get(1).replyToAlias());
        assertTrue(detail.comments().get(0).mine());
        assertFalse(detail.comments().get(1).mine());

        when(postMapper.selectById(2L)).thenReturn(post(2L, 1L, HoleService.STATUS_HIDDEN, null));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.detailPublic(2L, null)).getErrorCode());
    }

    @Test
    void createPostWithImagesStoresFilesAndSerializesUrls() {
        FileObject stored = new FileObject();
        stored.setId(5L);
        when(storedFileService.store(any(), anyLong(), anyString(), any(), anyLong())).thenReturn(stored);
        MockMultipartFile image = new MockMultipartFile("images", "a.png", "image/png", new byte[]{1, 2});

        HolePostView view = service.createPost(1L, "带图", List.of(image));

        verify(storedFileService).store(any(), anyLong(), anyString(), any(), anyLong());
        assertEquals(List.of("/api/v1/public/files/5/view"), view.images());
        verify(postMapper).updateById(any(HolePost.class));
    }

    @Test
    void createPostRejectsTooManyImagesAndTooLongContent() {
        List<org.springframework.web.multipart.MultipartFile> ten = java.util.stream.IntStream.range(0, 10)
                .mapToObj(i -> (org.springframework.web.multipart.MultipartFile) new MockMultipartFile("images", "i" + i + ".png", "image/png", new byte[]{1}))
                .toList();
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.createPost(1L, "带图", ten)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.createPost(1L, "a".repeat(5001), null)).getErrorCode());
    }

    @Test
    void addCommentReplySuccessSetsReplyAlias() {
        when(postMapper.selectById(1L)).thenReturn(post(1L, 1L, HoleService.STATUS_PUBLISHED, null));
        HoleComment parent = comment(11L, 1L, 2L, null, HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectById(11L)).thenReturn(parent);
        when(commentMapper.selectCount(any())).thenReturn(2L);

        HoleCommentView reply = service.addComment(1L, 1L, new HoleCommentRequest("回复内容", 11L));

        assertEquals("匿名同学#11", reply.replyToAlias());
        assertEquals(11L, reply.parentId());
        assertEquals(HoleService.STATUS_PUBLISHED, reply.status());
        verify(postMapper).update(isNull(), any());
    }

    @Test
    void addCommentToHiddenPostNotFound() {
        when(postMapper.selectById(2L)).thenReturn(post(2L, 1L, HoleService.STATUS_HIDDEN, null));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.addComment(1L, 2L, new HoleCommentRequest("评论", null))).getErrorCode());
        verify(commentMapper, never()).insert(any(HoleComment.class));
    }

    @Test
    void adminListMapsAuthorAndHandlesMissingAuthor() {
        HolePost withAuthor = post(1L, 1L, HoleService.STATUS_PUBLISHED, null);
        HolePost deletedAuthor = post(2L, 404L, HoleService.STATUS_PENDING, null);
        deletedAuthor.setSensitiveHit(1);
        Page<HolePost> page = new Page<>(1, 10);
        page.setRecords(List.of(withAuthor, deletedAuthor));
        page.setTotal(2);
        doReturn(page).when(postMapper).selectPage(any(), any());
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author));

        var result = service.adminList("PENDING", "内容", true, 1, 10);

        assertEquals(2L, result.total());
        AdminHolePostView first = result.records().get(0);
        assertEquals("小明", first.authorNickname());
        assertEquals("230210999", first.authorStudentNo());
        AdminHolePostView second = result.records().get(1);
        assertEquals("已注销用户", second.authorNickname());
        assertTrue(second.sensitiveHit());
    }

    @Test
    void adminCommentsAndCommentModeration() {
        when(postMapper.selectById(1L)).thenReturn(post(1L, 1L, HoleService.STATUS_PUBLISHED, null));
        HoleComment pending = comment(21L, 1L, 1L, null, HoleService.STATUS_PENDING);
        HoleComment published = comment(22L, 1L, 1L, 21L, HoleService.STATUS_PUBLISHED);
        when(commentMapper.selectList(any())).thenReturn(List.of(pending, published));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author));

        List<AdminHoleCommentView> views = service.adminComments(1L);
        assertEquals(2, views.size());
        assertEquals("小明", views.get(0).authorNickname());

        when(commentMapper.selectById(21L)).thenReturn(pending);
        when(commentMapper.selectById(22L)).thenReturn(published);
        when(commentMapper.selectCount(any())).thenReturn(1L);
        AdminHoleCommentView approved = service.adminApproveComment(21L);
        assertEquals(HoleService.STATUS_PUBLISHED, approved.status());
        verify(commentMapper).updateById(pending);

        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.adminApproveComment(21L)).getErrorCode());

        AdminHoleCommentView hidden = service.adminHideComment(22L);
        assertEquals(HoleService.STATUS_HIDDEN, hidden.status());

        AdminHoleCommentView restored = service.adminRestoreComment(22L);
        assertEquals(HoleService.STATUS_PUBLISHED, restored.status());

        service.adminDeleteComment(22L);
        verify(commentMapper).deleteById(22L);
    }

    @Test
    void adminRestorePostStateCheckAndAdminDelete() {
        HolePost published = post(1L, 1L, HoleService.STATUS_PUBLISHED, null);
        when(postMapper.selectById(1L)).thenReturn(published);
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.adminRestorePost(1L)).getErrorCode());
        HolePost hidden = post(2L, 1L, HoleService.STATUS_HIDDEN, null);
        when(postMapper.selectById(2L)).thenReturn(hidden);
        AdminHolePostView restored = service.adminRestorePost(2L);
        assertEquals(HoleService.STATUS_PUBLISHED, restored.status());

        service.adminDeletePost(2L);
        verify(postMapper).deleteById(2L);
    }

    @Test
    void unmuteUserClearsMutedUntil() {
        service.unmuteUser(1L);
        verify(userMapper).update(isNull(), any());
        when(userMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.unmuteUser(404L)).getErrorCode());
    }
}
