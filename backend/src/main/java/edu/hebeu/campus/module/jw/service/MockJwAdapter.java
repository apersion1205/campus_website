package edu.hebeu.campus.module.jw.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 开发/演示环境的模拟教务数据：按 userId 生成确定性的考试、课表与成绩，供前端与测试使用。
 * 真实对接时通过配置 campus.jw.mode=zf 切换到 ZfV9JwAdapter。
 */
@Component
public class MockJwAdapter implements JwAdapter {

    public static final String CODE = "mock";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public boolean requiresBinding() {
        return false;
    }

    @Override
    public boolean isBound(Long userId) {
        return true;
    }

    @Override
    public void bind(Long userId, String username, String password) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "当前为模拟教务模式，无需绑定教务账号");
    }

    @Override
    public void unbind(Long userId) {
        // 模拟模式无需解绑
    }

    @Override
    public List<JwExam> fetchExams(Long userId) {
        LocalDate today = LocalDate.now();
        List<JwExam> exams = new ArrayList<>();
        exams.add(new JwExam("mock-exam-" + userId + "-1", "数据结构 期末考试", "EXAM",
                LocalDateTime.of(today.plusDays(10), LocalTime.of(9, 0)),
                LocalDateTime.of(today.plusDays(10), LocalTime.of(11, 0)),
                "J01西106", "模拟数据（教务导入）"));
        exams.add(new JwExam("mock-exam-" + userId + "-2", "操作系统 期末考试", "EXAM",
                LocalDateTime.of(today.plusDays(12), LocalTime.of(14, 30)),
                LocalDateTime.of(today.plusDays(12), LocalTime.of(16, 30)),
                "J02东203", "模拟数据（教务导入）"));
        exams.add(new JwExam("mock-exam-" + userId + "-3", "高等数学 补考", "MAKEUP",
                LocalDateTime.of(today.plusDays(20), LocalTime.of(9, 0)),
                LocalDateTime.of(today.plusDays(20), LocalTime.of(11, 0)),
                "J01西101", "模拟数据（教务导入）"));
        return exams;
    }

    @Override
    public List<JwCourse> fetchTimetable(Long userId) {
        List<JwCourse> courses = new ArrayList<>();
        courses.add(new JwCourse("mock-course-" + userId + "-1", "数据结构", "王老师", "J01西106",
                1, 1, 2, 1, 16, "ALL", new BigDecimal("4.0"), "EXAM", 64));
        courses.add(new JwCourse("mock-course-" + userId + "-2", "操作系统", "李老师", "J02东203",
                2, 3, 4, 1, 16, "ALL", new BigDecimal("3.5"), "EXAM", 56));
        courses.add(new JwCourse("mock-course-" + userId + "-3", "计算机网络", "张老师", "J01西205",
                3, 5, 6, 1, 16, "ALL", new BigDecimal("3.0"), "ASSESS", 48));
        courses.add(new JwCourse("mock-course-" + userId + "-4", "大学英语", "刘老师", "J03北301",
                4, 3, 4, 1, 16, "ALL", new BigDecimal("2.0"), "EXAM", 32));
        courses.add(new JwCourse("mock-course-" + userId + "-5", "算法设计与分析", "赵老师", "J01西108",
                5, 7, 8, 1, 8, "ODD", new BigDecimal("2.0"), "ASSESS", 32));
        return courses;
    }

    @Override
    public List<JwGrade> fetchGrades(Long userId) {
        List<JwGrade> grades = new ArrayList<>();
        String term1 = "2026-2027 第一学期";
        grades.add(new JwGrade("mock-grade-" + userId + "-1", "数据结构", new BigDecimal("4.0"), "92", "4.2", term1, "专业必修"));
        grades.add(new JwGrade("mock-grade-" + userId + "-2", "操作系统", new BigDecimal("3.5"), "88", "3.7", term1, "专业必修"));
        grades.add(new JwGrade("mock-grade-" + userId + "-3", "计算机网络", new BigDecimal("3.0"), "优秀", "4.5", term1, "专业选修"));
        grades.add(new JwGrade("mock-grade-" + userId + "-4", "大学英语", new BigDecimal("2.0"), "81", "3.1", term1, "公共必修"));
        String term2 = "2025-2026 第二学期";
        grades.add(new JwGrade("mock-grade-" + userId + "-5", "高等数学（下）", new BigDecimal("5.0"), "77", "2.7", term2, "公共必修"));
        grades.add(new JwGrade("mock-grade-" + userId + "-6", "线性代数", new BigDecimal("2.5"), "85", "3.5", term2, "公共必修"));
        return grades;
    }
}
