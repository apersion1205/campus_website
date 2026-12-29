package edu.hebeu.campus.module.jw.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 教务适配层的数据传输对象（与具体教务系统实现解耦）。
 */
public final class JwDtos {

    private JwDtos() {
    }

    /** 教务侧的考试/补考安排 */
    public record JwExam(String jwId, String title, String eventType, LocalDateTime startTime, LocalDateTime endTime,
                         String location, String remark) {
    }

    /** 教务侧的课程表条目 */
    public record JwCourse(String jwId, String name, String teacher, String location, Integer weekday,
                           Integer startSection, Integer endSection, Integer startWeek, Integer endWeek,
                           String weekType, BigDecimal credit, String assessmentType, Integer hours) {
    }

    /** 教务侧的成绩条目（按学期展示） */
    public record JwGrade(String jwId, String courseName, BigDecimal credit, String score, String gpa,
                          String termName, String courseType) {
    }

    /** 教务学籍信息（来自正方学生个人信息页面） */
    public record JwStudentProfile(String studentNo, String name, String college, String major,
                                   String className, String grade, String gender, String nation,
                                   String politicalStatus) {
    }
}
