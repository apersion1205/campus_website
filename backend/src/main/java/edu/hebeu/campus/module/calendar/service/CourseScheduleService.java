package edu.hebeu.campus.module.calendar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CourseRequest;
import edu.hebeu.campus.module.calendar.entity.CourseSchedule;
import edu.hebeu.campus.module.calendar.mapper.CourseScheduleMapper;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 个人课程表：手动增删改 + 教务课表导入（按 jw_course_id 幂等）。
 */
@Service
public class CourseScheduleService {

    public static final String SOURCE_MANUAL = "MANUAL";
    public static final String SOURCE_JW_IMPORT = "JW_IMPORT";

    private final CourseScheduleMapper mapper;
    private final JwAdapter jwAdapter;

    public CourseScheduleService(CourseScheduleMapper mapper, JwAdapter jwAdapter) {
        this.mapper = mapper;
        this.jwAdapter = jwAdapter;
    }

    public List<CourseSchedule> list(Long userId) {
        return mapper.selectList(Wrappers.<CourseSchedule>lambdaQuery()
                .eq(CourseSchedule::getUserId, userId)
                .orderByAsc(CourseSchedule::getWeekday, CourseSchedule::getStartSection, CourseSchedule::getId));
    }

    @Transactional
    public CourseSchedule create(Long userId, CourseRequest request) {
        CourseSchedule course = new CourseSchedule();
        course.setUserId(userId);
        apply(course, request);
        course.setSource(SOURCE_MANUAL);
        mapper.insert(course);
        return course;
    }

    @Transactional
    public CourseSchedule update(Long userId, Long id, CourseRequest request) {
        CourseSchedule course = requireOwned(userId, id);
        apply(course, request);
        mapper.updateById(course);
        return course;
    }

    public void delete(Long userId, Long id) {
        requireOwned(userId, id);
        mapper.deleteById(id);
    }

    @Transactional
    public int importCourses(Long userId) {
        List<JwCourse> courses = jwAdapter.fetchTimetable(userId);
        int imported = 0;
        for (JwCourse item : courses) {
            CourseSchedule existing = mapper.selectOne(Wrappers.<CourseSchedule>lambdaQuery()
                    .eq(CourseSchedule::getUserId, userId)
                    .eq(CourseSchedule::getJwCourseId, item.jwId())
                    .last("LIMIT 1"));
            if (existing == null) {
                CourseSchedule course = new CourseSchedule();
                course.setUserId(userId);
                copyFromJw(course, item);
                course.setSource(SOURCE_JW_IMPORT);
                course.setJwCourseId(item.jwId());
                mapper.insert(course);
            } else {
                copyFromJw(existing, item);
                existing.setSource(SOURCE_JW_IMPORT);
                mapper.updateById(existing);
            }
            imported++;
        }
        return imported;
    }

    private void copyFromJw(CourseSchedule course, JwCourse item) {
        course.setName(item.name());
        course.setTeacher(item.teacher());
        course.setLocation(item.location());
        course.setWeekday(item.weekday());
        course.setStartSection(item.startSection());
        course.setEndSection(item.endSection());
        course.setStartWeek(item.startWeek());
        course.setEndWeek(item.endWeek());
        course.setWeekType(item.weekType());
        course.setCredit(item.credit());
        course.setAssessmentType(item.assessmentType());
        course.setHours(item.hours());
    }

    private CourseSchedule requireOwned(Long userId, Long id) {
        CourseSchedule course = mapper.selectById(id);
        if (course == null || !course.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private void apply(CourseSchedule course, CourseRequest request) {
        if (request.endSection() < request.startSection()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束节次不能小于开始节次");
        }
        int startWeek = request.startWeek() == null ? 1 : request.startWeek();
        int endWeek = request.endWeek() == null ? 16 : request.endWeek();
        if (endWeek < startWeek) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束周不能小于开始周");
        }
        course.setName(request.name().trim());
        course.setTeacher(request.teacher());
        course.setLocation(request.location());
        course.setWeekday(request.weekday());
        course.setStartSection(request.startSection());
        course.setEndSection(request.endSection());
        course.setStartWeek(startWeek);
        course.setEndWeek(endWeek);
        course.setWeekType(request.weekType() == null ? "ALL" : request.weekType());
        course.setCredit(request.credit());
        course.setAssessmentType(request.assessmentType() == null ? "UNDECIDED" : request.assessmentType());
        course.setHours(request.hours());
    }
}
