package edu.hebeu.campus.module.jw.service;

import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;

import java.util.List;

/**
 * 教务适配层：隔离具体教务系统（当前为正方 V9）的登录与解析细节。
 * 一期提供 MockJwAdapter（开发/演示）与真实实现（待教务联调后补齐）。
 */
public interface JwAdapter {

    /** 拉取用户本人的考试/补考安排 */
    List<JwExam> fetchExams(Long userId);

    /** 拉取用户本人的课程表 */
    List<JwCourse> fetchTimetable(Long userId);
}
