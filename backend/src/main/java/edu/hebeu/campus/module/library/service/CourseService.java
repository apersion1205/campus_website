package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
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
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CourseService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_HIDDEN = "HIDDEN";
    public static final int MAX_TEXTBOOK_IMAGES = 6;
    public static final long MAX_TEXTBOOK_IMAGE_SIZE = 5L * 1024 * 1024;

    private final CourseMapper courseMapper;
    private final MaterialMapper materialMapper;
    private final StoredFileService storedFileService;
    private final ObjectMapper objectMapper;

    public CourseService(CourseMapper courseMapper, MaterialMapper materialMapper,
                         StoredFileService storedFileService, ObjectMapper objectMapper) {
        this.courseMapper = courseMapper;
        this.materialMapper = materialMapper;
        this.storedFileService = storedFileService;
        this.objectMapper = objectMapper;
    }

    public List<CourseView> search(String keyword, String teacher, Integer year, boolean onlyActive) {
        LambdaQueryWrapper<Course> query = Wrappers.<Course>lambdaQuery();
        if (onlyActive) {
            query.eq(Course::getStatus, STATUS_ACTIVE);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.like(Course::getName, keyword.trim());
        }
        if (teacher != null && !teacher.isBlank()) {
            query.like(Course::getTeacher, teacher.trim());
        }
        if (year != null) {
            query.eq(Course::getYear, year);
        }
        query.orderByDesc(Course::getYear, Course::getId);
        return toViews(courseMapper.selectList(query));
    }

    public CourseView view(Long id) {
        Course course = require(id);
        return toViews(List.of(course)).get(0);
    }

    public Course require(Long id) {
        Course course = courseMapper.selectById(id);
        if (course == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    public Course requireActive(Long id) {
        Course course = require(id);
        if (!STATUS_ACTIVE.equals(course.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或已下架");
        }
        return course;
    }

    public Course create(CourseRequest request, Long operatorId) {
        Course course = new Course();
        apply(course, request);
        course.setStatus(request.status() == null ? STATUS_ACTIVE : request.status());
        course.setCreatedBy(operatorId);
        courseMapper.insert(course);
        return course;
    }

    public Course update(Long id, CourseRequest request) {
        Course course = require(id);
        apply(course, request);
        if (request.status() != null) {
            course.setStatus(request.status());
        }
        courseMapper.updateById(course);
        return course;
    }

    public void delete(Long id) {
        require(id);
        courseMapper.deleteById(id);
    }

    // ---------- 教材照 ----------

    public CourseView addTextbookImage(Long courseId, MultipartFile image, String name, Long operatorId) {
        Course course = require(courseId);
        List<TextbookImage> images = new ArrayList<>(parseTextbookImages(course.getTextbookImages()));
        if (images.size() >= MAX_TEXTBOOK_IMAGES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "每门课程最多添加 " + MAX_TEXTBOOK_IMAGES + " 张教材照");
        }
        FileObject stored = storedFileService.store(image, operatorId, "course-textbook",
                StoredFileService.IMAGE_EXT, MAX_TEXTBOOK_IMAGE_SIZE);
        String cleanName = blankToNull(name);
        if (cleanName != null && cleanName.length() > 64) {
            cleanName = cleanName.substring(0, 64);
        }
        images.add(new TextbookImage(stored.getId(), cleanName));
        saveTextbookImages(course, images);
        return view(courseId);
    }

    public CourseView removeTextbookImage(Long courseId, Long fileId) {
        Course course = require(courseId);
        List<TextbookImage> images = new ArrayList<>(parseTextbookImages(course.getTextbookImages()));
        boolean removed = images.removeIf(img -> Objects.equals(img.fileId(), fileId));
        if (!removed) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "教材照不存在");
        }
        saveTextbookImages(course, images);
        return view(courseId);
    }

    private void saveTextbookImages(Course course, List<TextbookImage> images) {
        String json;
        try {
            json = images.isEmpty() ? null : objectMapper.writeValueAsString(images);
        } catch (Exception ex) {
            throw new IllegalStateException("保存教材照失败", ex);
        }
        course.setTextbookImages(json);
        // 使用 UpdateWrapper 显式 set，确保删除最后一张教材照时可将列更新为 NULL
        courseMapper.update(null, Wrappers.<Course>lambdaUpdate()
                .eq(Course::getId, course.getId())
                .set(Course::getTextbookImages, json));
    }

    public List<TextbookImage> parseTextbookImages(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<TextbookImage> parsed = objectMapper.readValue(json, new TypeReference<List<TextbookImage>>() {
            });
            return parsed == null ? List.of() : parsed;
        } catch (Exception ex) {
            return List.of();
        }
    }

    public Map<Long, String> courseNames(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return courseMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Course::getId, Course::getName));
    }

    private List<CourseView> toViews(List<Course> courses) {
        if (courses.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = courses.stream().map(Course::getId).collect(Collectors.toSet());
        Map<Long, Long> counts = new HashMap<>();
        List<Material> materials = materialMapper.selectList(Wrappers.<Material>lambdaQuery()
                .eq(Material::getStatus, MaterialService.STATUS_APPROVED)
                .eq(Material::getCategory, MaterialService.CATEGORY_COURSE)
                .in(Material::getCourseId, ids));
        for (Material material : materials) {
            if (material.getCourseId() != null) {
                counts.merge(material.getCourseId(), 1L, Long::sum);
            }
        }
        return courses.stream().map(c -> new CourseView(c.getId(), c.getName(), c.getTeacher(), c.getYear(),
                c.getDescription(), c.getStatus(), counts.getOrDefault(c.getId(), 0L),
                parseTextbookImages(c.getTextbookImages()))).toList();
    }

    private void apply(Course course, CourseRequest request) {
        course.setName(request.name().trim());
        course.setTeacher(blankToNull(request.teacher()));
        course.setYear(request.year());
        course.setDescription(blankToNull(request.description()));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
