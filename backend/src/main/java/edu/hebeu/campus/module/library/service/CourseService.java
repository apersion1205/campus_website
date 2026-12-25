package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseView;
import edu.hebeu.campus.module.library.entity.Course;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.mapper.CourseMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CourseService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private final CourseMapper courseMapper;
    private final MaterialMapper materialMapper;

    public CourseService(CourseMapper courseMapper, MaterialMapper materialMapper) {
        this.courseMapper = courseMapper;
        this.materialMapper = materialMapper;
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
                .select(Material::getCourseId)
                .eq(Material::getStatus, MaterialService.STATUS_APPROVED)
                .eq(Material::getCategory, MaterialService.CATEGORY_COURSE)
                .in(Material::getCourseId, ids));
        for (Material material : materials) {
            if (material.getCourseId() != null) {
                counts.merge(material.getCourseId(), 1L, Long::sum);
            }
        }
        return courses.stream().map(c -> new CourseView(c.getId(), c.getName(), c.getTeacher(), c.getYear(),
                c.getDescription(), c.getStatus(), counts.getOrDefault(c.getId(), 0L))).toList();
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
