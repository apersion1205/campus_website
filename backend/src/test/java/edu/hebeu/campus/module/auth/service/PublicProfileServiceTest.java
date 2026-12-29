package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.PublicProfileDtos.PublicProfileView;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.service.CourseService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicProfileServiceTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final MaterialMapper materialMapper = mock(MaterialMapper.class);
    private final MaterialCommentMapper commentMapper = mock(MaterialCommentMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final PublicProfileService service = new PublicProfileService(userMapper, materialMapper, commentMapper, courseService);

    private SysUser user;
    private Material material;
    private MaterialComment comment;

    @BeforeEach
    void setUp() {
        user = new SysUser();
        user.setId(2L);
        user.setStudentNo("230210207");
        user.setRealName("真实姓名");
        user.setQq("123456789");
        user.setNickname("小明");
        user.setAvatarUrl("/a.png");
        user.setSignature("签名");
        user.setCollege("计算机学院");
        user.setMajor("软件工程");
        user.setStatus("ACTIVE");
        user.setCreatedAt(LocalDateTime.of(2026, 9, 1, 8, 0));
        when(userMapper.selectById(2L)).thenReturn(user);

        material = new Material();
        material.setId(1L);
        material.setTitle("操作系统笔记");
        material.setCategory("COURSE");
        material.setCourseId(10L);
        material.setUploaderId(2L);
        material.setStatus("APPROVED");
        material.setLikeCount(2);
        material.setCommentCount(1);
        material.setRatingAvg(new BigDecimal("4.50"));
        material.setUpdatedAt(LocalDateTime.of(2026, 12, 1, 12, 0));
        when(materialMapper.selectList(any())).thenReturn(List.of(material));
        when(materialMapper.selectBatchIds(any())).thenReturn(List.of(material));
        when(courseService.courseNames(eq(Set.of(10L)))).thenReturn(Map.of(10L, "操作系统"));

        comment = new MaterialComment();
        comment.setId(5L);
        comment.setMaterialId(1L);
        comment.setUserId(2L);
        comment.setContent("写得很清楚");
        comment.setStatus("APPROVED");
        comment.setLikeCount(3);
        comment.setCreatedAt(LocalDateTime.of(2026, 12, 2, 9, 0));
        when(commentMapper.selectList(any())).thenReturn(List.of(comment));
    }

    @Test
    void profileReturnsPublicFieldsStatsAndRecentActivity() {
        PublicProfileView view = service.profile(2L);

        assertEquals(2L, view.id());
        assertEquals("小明", view.nickname());
        assertEquals("/a.png", view.avatarUrl());
        assertEquals("签名", view.signature());
        assertEquals("计算机学院", view.college());
        assertEquals(1L, view.materialCount());
        assertEquals(1L, view.commentCount());
        assertEquals(5L, view.receivedLikes());
        assertEquals(1, view.materials().size());
        assertEquals("操作系统", view.materials().get(0).courseName());
        assertEquals(2, view.materials().get(0).likeCount());
        assertEquals(1, view.comments().size());
        assertEquals("操作系统笔记", view.comments().get(0).materialTitle());
        assertEquals("写得很清楚", view.comments().get(0).content());
        // 公开 DTO 不包含隐私字段
        boolean hasPrivateField = java.util.Arrays.stream(PublicProfileView.class.getRecordComponents())
                .anyMatch(c -> c.getName().equals("studentNo") || c.getName().equals("qq") || c.getName().equals("realName"));
        org.junit.jupiter.api.Assertions.assertFalse(hasPrivateField);
    }

    @Test
    void profileRejectsMissingOrDisabledUser() {
        when(userMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.profile(404L)).getErrorCode());
        SysUser disabled = new SysUser();
        disabled.setId(3L);
        disabled.setStatus("DISABLED");
        when(userMapper.selectById(3L)).thenReturn(disabled);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.profile(3L)).getErrorCode());
    }

    @Test
    void profileHidesPrivateSectionsWhenSwitchesOff() {
        user.setShowCollegeMajor(0);
        user.setShowActivity(0);

        PublicProfileView view = service.profile(2L);

        assertEquals("小明", view.nickname());
        org.junit.jupiter.api.Assertions.assertNull(view.college());
        org.junit.jupiter.api.Assertions.assertNull(view.major());
        assertEquals(0, view.materials().size());
        assertEquals(0, view.comments().size());
        // 统计数字仍保留
        assertEquals(1L, view.materialCount());
        assertEquals(1L, view.commentCount());
    }
}
