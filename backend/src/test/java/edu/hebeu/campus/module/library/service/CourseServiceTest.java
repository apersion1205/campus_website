package edu.hebeu.campus.module.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.TextbookImage;
import edu.hebeu.campus.module.library.entity.Course;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.mapper.CourseMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CourseServiceTest {

    private final CourseMapper courseMapper = mock(CourseMapper.class);
    private final MaterialMapper materialMapper = mock(MaterialMapper.class);
    private final StoredFileService storedFileService = mock(StoredFileService.class);
    private final CourseService service = new CourseService(courseMapper, materialMapper, storedFileService, new ObjectMapper());

    @BeforeEach
    void setUp() {
        edu.hebeu.campus.support.TableInfoTestSupport.init(Course.class);
        when(materialMapper.selectList(any())).thenReturn(List.of());
    }

    private Course course(Long id, String name, String teacher, Integer year, String status) {
        Course c = new Course();
        c.setId(id);
        c.setName(name);
        c.setTeacher(teacher);
        c.setYear(year);
        c.setStatus(status);
        return c;
    }

    @Test
    void searchCountsOnlyApprovedCourseMaterialsPerCourse() {
        Course c1 = course(1L, "数据结构", "王老师", 2026, CourseService.STATUS_ACTIVE);
        Course c2 = course(2L, "操作系统", "李老师", 2025, CourseService.STATUS_ACTIVE);
        when(courseMapper.selectList(any())).thenReturn(List.of(c1, c2));
        Material m1 = new Material();
        m1.setCourseId(1L);
        Material m2 = new Material();
        m2.setCourseId(1L);
        when(materialMapper.selectList(any())).thenReturn(List.of(m1, m2));

        List<CourseView> views = service.search("数据", "王", 2026, true);

        assertEquals(2, views.size());
        assertEquals(2L, views.get(0).materialCount());
        assertEquals(0L, views.get(1).materialCount());
    }

    @Test
    void searchEmptyReturnsEmptyWithoutMaterialQuery() {
        when(courseMapper.selectList(any())).thenReturn(List.of());
        assertTrue(service.search(null, null, null, true).isEmpty());
    }

    @Test
    void viewAndRequireHandleMissingAndHidden() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "数据结构", "王老师", 2026, CourseService.STATUS_ACTIVE));
        CourseView view = service.view(1L);
        assertEquals("数据结构", view.name());
        assertEquals(1L, service.requireActive(1L).getId());

        when(courseMapper.selectById(2L)).thenReturn(course(2L, "旧课程", null, 2024, CourseService.STATUS_HIDDEN));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.requireActive(2L)).getErrorCode());

        when(courseMapper.selectById(3L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.require(3L)).getErrorCode());
    }

    @Test
    void createAppliesDefaultsAndTrimsFields() {
        CourseRequest request = new CourseRequest("  计算机网络  ", "  ", 2026, "  简介  ", null);

        Course created = service.create(request, 8L);

        assertEquals("计算机网络", created.getName());
        assertNull(created.getTeacher());
        assertEquals("简介", created.getDescription());
        assertEquals(CourseService.STATUS_ACTIVE, created.getStatus());
        assertEquals(8L, created.getCreatedBy());
        verify(courseMapper).insert(created);
    }

    @Test
    void updateChangesStatusOnlyWhenProvided() {
        Course existing = course(1L, "数据结构", "王老师", 2026, CourseService.STATUS_ACTIVE);
        when(courseMapper.selectById(1L)).thenReturn(existing);

        service.update(1L, new CourseRequest("数据结构（新）", "李老师", 2027, null, null));
        assertEquals("数据结构（新）", existing.getName());
        assertEquals(CourseService.STATUS_ACTIVE, existing.getStatus());

        service.update(1L, new CourseRequest("数据结构（新）", "李老师", 2027, null, CourseService.STATUS_HIDDEN));
        assertEquals(CourseService.STATUS_HIDDEN, existing.getStatus());
        verify(courseMapper, org.mockito.Mockito.times(2)).updateById(existing);
    }

    @Test
    void deleteRequiresExistingCourse() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "数据结构", null, 2026, CourseService.STATUS_ACTIVE));
        service.delete(1L);
        verify(courseMapper).deleteById(1L);
        when(courseMapper.selectById(2L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(2L)).getErrorCode());
    }

    @Test
    void courseNamesReturnsEmptyForNullOrEmptyIds() {
        assertTrue(service.courseNames(null).isEmpty());
        assertTrue(service.courseNames(Set.of()).isEmpty());
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(course(1L, "数据结构", null, 2026, "ACTIVE")));
        assertEquals(Map.of(1L, "数据结构"), service.courseNames(Set.of(1L)));
    }

    @Test
    void textbookImagesAddAndRemovePersistJson() {
        Course existing = course(1L, "操作系统", "李老师", 2026, CourseService.STATUS_ACTIVE);
        when(courseMapper.selectById(1L)).thenReturn(existing);
        FileObject stored = new FileObject();
        stored.setId(33L);
        MultipartFile file = mock(MultipartFile.class);
        when(storedFileService.store(eq(file), eq(8L), eq("course-textbook"),
                eq(StoredFileService.IMAGE_EXT), eq(CourseService.MAX_TEXTBOOK_IMAGE_SIZE))).thenReturn(stored);

        CourseView view = service.addTextbookImage(1L, file, "  《操作系统概念》  ", 8L);

        assertEquals(1, view.textbookImages().size());
        assertEquals(new TextbookImage(33L, "《操作系统概念》"), view.textbookImages().get(0));
        verify(courseMapper).update(org.mockito.ArgumentMatchers.isNull(), any());

        CourseView removed = service.removeTextbookImage(1L, 33L);
        assertTrue(removed.textbookImages().isEmpty());
        assertNull(existing.getTextbookImages());

        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.removeTextbookImage(1L, 999L)).getErrorCode());
    }

    @Test
    void parseTextbookImagesToleratesInvalidJson() {
        assertTrue(service.parseTextbookImages(null).isEmpty());
        assertTrue(service.parseTextbookImages("not-json").isEmpty());
        assertEquals(1, service.parseTextbookImages("[{\"fileId\":5,\"name\":\"教材\"}]").size());
    }
}
