package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialDetail;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialSummary;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialUpdateRequest;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialAttachment;
import edu.hebeu.campus.module.library.entity.MaterialRating;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaterialServiceTest {

    private static final long UPLOADER = 7L;
    private static final long OTHER = 9L;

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

    @BeforeEach
    void setUp() {
        doAnswer(inv -> {
            Material m = inv.getArgument(0);
            m.setId(100L);
            return 1;
        }).when(materialMapper).insert(any(Material.class));
        doAnswer(inv -> {
            FileObject f = inv.getArgument(0);
            f.setId(77L);
            return 1;
        }).when(fileObjectMapper).insert(any(FileObject.class));
        when(attachmentMapper.selectList(any())).thenReturn(List.of());
        when(commentMapper.selectList(any())).thenReturn(List.of());
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(sysUser(UPLOADER, "上传同学")));
        when(courseService.courseNames(any())).thenReturn(Map.of());
    }

    private SysUser sysUser(Long id, String nickname) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setNickname(nickname);
        return u;
    }

    private Material material(Long id, Long uploaderId, String status) {
        Material m = new Material();
        m.setId(id);
        m.setTitle("数据结构复习提纲");
        m.setCategory(MaterialService.CATEGORY_COURSE);
        m.setCourseId(5L);
        m.setUploaderId(uploaderId);
        m.setStatus(status);
        m.setRatingAvg(BigDecimal.ZERO);
        m.setRatingCount(0);
        m.setCommentCount(0);
        m.setViewCount(10);
        return m;
    }

    // ---------- 上传 ----------

    @Test
    void uploadRejectsBlankOrTooLongTitle() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "  ", "RESOURCE", null, null, null)).getErrorCode());
        String longTitle = "a".repeat(129);
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, longTitle, "RESOURCE", null, null, null)).getErrorCode());
        verify(materialMapper, never()).insert(any(Material.class));
    }

    @Test
    void uploadRejectsInvalidCategory() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "标题", "UNKNOWN", null, null, null)).getErrorCode());
    }

    @Test
    void uploadCourseRequiresExistingActiveCourse() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "标题", "COURSE", null, "正文", null)).getErrorCode());

        Material created = service.upload(UPLOADER, " 标题 ", "COURSE", 5L, "正文", List.of());
        verify(courseService).requireActive(5L);
        assertEquals(5L, created.getCourseId());
        assertEquals(MaterialService.STATUS_PENDING, created.getStatus());
        assertEquals("标题", created.getTitle());
        assertEquals(UPLOADER, created.getUploaderId());
    }

    @Test
    void uploadResourceIgnoresCourseId() {
        Material created = service.upload(UPLOADER, "资源分享", "RESOURCE", 5L, null, null);

        assertNull(created.getCourseId());
        verify(courseService, never()).requireActive(anyLong());
    }

    @Test
    void uploadRejectsTooManyFiles() {
        List<MultipartFile> files = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> (MultipartFile) new MockMultipartFile("files", "f" + i + ".md", "text/markdown", new byte[]{1}))
                .toList();
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "标题", "RESOURCE", null, null, files)).getErrorCode());
    }

    @Test
    void uploadRejectsExecutableAttachment() {
        MockMultipartFile exe = new MockMultipartFile("files", "evil.exe", "application/octet-stream", new byte[]{1, 2});

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "标题", "RESOURCE", null, null, List.of(exe)));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(fileStorageService, never()).upload(anyString(), any(), anyLong(), any());
    }

    @Test
    void uploadRejectsOversizedAttachment() {
        MultipartFile huge = mock(MultipartFile.class);
        when(huge.isEmpty()).thenReturn(false);
        when(huge.getSize()).thenReturn(20L * 1024 * 1024 + 1);
        when(huge.getOriginalFilename()).thenReturn("big.pdf");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.upload(UPLOADER, "标题", "RESOURCE", null, null, List.of(huge)));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(fileStorageService, never()).upload(anyString(), any(), anyLong(), any());
    }

    @Test
    void uploadStoresAttachmentToMinioAndLinksIt() {
        MockMultipartFile file = new MockMultipartFile("files", "dir/笔记.md", "text/markdown",
                "hello".getBytes(StandardCharsets.UTF_8));

        Material created = service.upload(UPLOADER, "标题", "RESOURCE", null, "正文", List.of(file));

        assertEquals(100L, created.getId());
        verify(fileStorageService).upload(anyString(), any(), eq(5L), eq("text/markdown"));
        verify(fileObjectMapper).insert(any(FileObject.class));
        verify(attachmentMapper).insert(any(MaterialAttachment.class));
    }

    // ---------- 编辑 / 删除 ----------

    @Test
    void updateOwnRejectsOtherUserAndResetsToPendingForOwner() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.updateOwn(OTHER, 1L, new MaterialUpdateRequest("x", null))).getErrorCode());

        Material updated = service.updateOwn(UPLOADER, 1L, new MaterialUpdateRequest("新标题", "新正文"));
        assertEquals("新标题", updated.getTitle());
        assertEquals(MaterialService.STATUS_PENDING, updated.getStatus());
        assertNull(updated.getReviewRemark());
        verify(materialMapper).updateById(updated);
    }

    @Test
    void deleteOwnOnlyAllowsUploader() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.deleteOwn(OTHER, 1L)).getErrorCode());
        service.deleteOwn(UPLOADER, 1L);
        verify(materialMapper).deleteById(1L);
    }

    // ---------- 详情 / 检索 ----------

    @Test
    void detailCountsViewsThroughRedisBufferWithoutRowUpdate() {
        Material m = material(1L, UPLOADER, MaterialService.STATUS_APPROVED);
        when(materialMapper.selectById(1L)).thenReturn(m);
        when(viewCountService.increment(1L)).thenReturn(3L);
        when(ratingMapper.selectOne(any())).thenReturn(null);

        MaterialDetail detail = service.detail(1L, OTHER, false);

        assertEquals(13, detail.viewCount());
        assertEquals("上传同学", detail.uploaderNickname());
        assertNull(detail.myRating());
        verify(viewCountService).increment(1L);
        verify(materialMapper, never()).update(any(), any());
    }

    @Test
    void detailReturnsMyRatingWhenLoggedIn() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));
        when(viewCountService.increment(1L)).thenReturn(1L);
        MaterialRating rating = new MaterialRating();
        rating.setScore(5);
        rating.setMaterialId(1L);
        rating.setUserId(OTHER);
        when(ratingMapper.selectOne(any())).thenReturn(rating);

        assertEquals(5, service.detail(1L, OTHER, false).myRating());
    }

    @Test
    void detailRejectsUnpublishedUnlessReviewer() {
        when(materialMapper.selectById(2L)).thenReturn(material(2L, UPLOADER, MaterialService.STATUS_PENDING));

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.detail(2L, OTHER, false)).getErrorCode());

        when(viewCountService.increment(2L)).thenReturn(1L);
        assertNotNull(service.detail(2L, 1L, true));
    }

    @Test
    void searchReturnsSummariesWithCourseNicknameAndAttachmentCount() {
        Material m = material(1L, UPLOADER, MaterialService.STATUS_APPROVED);
        Page<Material> page = new Page<>(1, 10);
        page.setRecords(List.of(m));
        page.setTotal(1);
        doReturn(page).when(materialMapper).selectPage(any(), any());
        MaterialAttachment attachment = new MaterialAttachment();
        attachment.setMaterialId(1L);
        attachment.setFileId(77L);
        when(attachmentMapper.selectList(any())).thenReturn(List.of(attachment));
        when(courseService.courseNames(any())).thenReturn(Map.of(5L, "数据结构"));

        PageResult<MaterialSummary> result = service.search("COURSE", 5L, "数据结构", "rating", 1, 10);

        assertEquals(1L, result.total());
        MaterialSummary summary = result.records().get(0);
        assertEquals("数据结构", summary.courseName());
        assertEquals("上传同学", summary.uploaderNickname());
        assertEquals(1, summary.attachmentCount());
    }

    // ---------- 评分 ----------

    @Test
    void rateValidatesMaterialStatusAndScore() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_PENDING));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.rate(OTHER, 1L, 5)).getErrorCode());

        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.rate(OTHER, 1L, 0)).getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.rate(OTHER, 1L, 6)).getErrorCode());
        verify(ratingMapper, never()).insert(any(MaterialRating.class));
    }

    @Test
    void rateInsertsFirstRatingAndAggregatesAverage() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));
        when(ratingMapper.selectOne(any())).thenReturn(null);
        MaterialRating r1 = new MaterialRating();
        r1.setScore(3);
        MaterialRating r2 = new MaterialRating();
        r2.setScore(5);
        when(ratingMapper.selectList(any())).thenReturn(List.of(r1, r2));

        service.rate(OTHER, 1L, 5);

        verify(ratingMapper).insert(any(MaterialRating.class));
        verify(materialMapper).update(isNull(), any());
    }

    @Test
    void rateUpdatesExistingRatingAndSkipsWhenUnchanged() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_APPROVED));
        MaterialRating existing = new MaterialRating();
        existing.setId(3L);
        existing.setScore(4);
        existing.setMaterialId(1L);
        existing.setUserId(OTHER);
        when(ratingMapper.selectOne(any())).thenReturn(existing);

        service.rate(OTHER, 1L, 4);
        verify(ratingMapper, never()).updateById(any(MaterialRating.class));
        verify(materialMapper, never()).update(any(), any());

        when(ratingMapper.selectList(any())).thenReturn(List.of(existing));
        service.rate(OTHER, 1L, 2);
        assertEquals(2, existing.getScore());
        verify(ratingMapper).updateById(existing);
        verify(materialMapper).update(isNull(), any());
    }

    // ---------- 审核状态流转 ----------

    @Test
    void approveRejectHideRestoreStateMachine() {
        when(materialMapper.selectById(1L)).thenReturn(material(1L, UPLOADER, MaterialService.STATUS_PENDING));
        when(materialMapper.selectById(2L)).thenReturn(material(2L, UPLOADER, MaterialService.STATUS_PENDING));

        Material pending = material(1L, UPLOADER, MaterialService.STATUS_PENDING);
        when(materialMapper.selectById(1L)).thenReturn(pending);
        assertEquals(MaterialService.STATUS_APPROVED, service.approve(1L, 1L).getStatus());
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.approve(1L, 1L)).getErrorCode());
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.reject(1L, 1L, "x")).getErrorCode());

        Material pending2 = material(2L, UPLOADER, MaterialService.STATUS_PENDING);
        when(materialMapper.selectById(2L)).thenReturn(pending2);
        Material rejected = service.reject(2L, 1L, "内容不符");
        assertEquals(MaterialService.STATUS_REJECTED, rejected.getStatus());
        assertEquals("内容不符", rejected.getReviewRemark());

        Material approved = material(3L, UPLOADER, MaterialService.STATUS_APPROVED);
        when(materialMapper.selectById(3L)).thenReturn(approved);
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.restore(3L, 1L)).getErrorCode());
        assertEquals(MaterialService.STATUS_HIDDEN, service.hide(3L, 1L).getStatus());
        assertEquals(MaterialService.STATUS_APPROVED, service.restore(3L, 1L).getStatus());
    }

    @Test
    void requireFileThrowsWhenMissing() {
        when(fileObjectMapper.selectById(99L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.requireFile(99L)).getErrorCode());
        FileObject file = new FileObject();
        file.setId(1L);
        when(fileObjectMapper.selectById(1L)).thenReturn(file);
        assertEquals(1L, service.requireFile(1L).getId());
        verify(fileObjectMapper, times(1)).selectById(1L);
    }
}
