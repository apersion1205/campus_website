package edu.hebeu.campus.module.jw.service;

import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;

import java.util.List;

/**
 * 教务适配层：隔离正方 V9 教务系统的登录、会话与解析细节。
 * <p>
 * 无学期参数的 fetch* 方法使用当前学期；带 xnm（学年起始年）/ xqm（学期代码 3/12/16）的方法用于按学期查询。
 */
public interface JwAdapter {

    /** 适配器标识：zf-v9 */
    String code();

    /** 指定用户当前是否已绑定且会话有效 */
    boolean isBound(Long userId);

    /** 绑定教务账号并建立会话（密码仅用于本次登录，不落库） */
    void bind(Long userId, String username, String password);

    /** 解除绑定（删除/失效会话） */
    void unbind(Long userId);

    /** 拉取用户本人的考试/补考安排（当前学期） */
    List<JwExam> fetchExams(Long userId);

    /** 拉取用户本人的课程表（当前学期） */
    List<JwCourse> fetchTimetable(Long userId);

    /** 拉取用户本人的成绩（当前学期） */
    List<JwGrade> fetchGrades(Long userId);

    /** 拉取用户本人的教务学籍信息（姓名、学院、专业、班级等）；暂不支持时返回 null */
    default JwStudentProfile fetchProfile(Long userId) {
        return null;
    }

    default List<JwExam> fetchExams(Long userId, Integer xnm, Integer xqm) {
        return fetchExams(userId);
    }

    default List<JwCourse> fetchTimetable(Long userId, Integer xnm, Integer xqm) {
        return fetchTimetable(userId);
    }

    default List<JwGrade> fetchGrades(Long userId, Integer xnm, Integer xqm) {
        return fetchGrades(userId);
    }

    /**
     * 按成绩排序查询成绩：sortName 为教务排序字段（如 cj），sortOrder 为 asc / desc；为空时使用教务默认顺序。
     */
    default List<JwGrade> fetchGrades(Long userId, Integer xnm, Integer xqm, String sortName, String sortOrder) {
        return fetchGrades(userId, xnm, xqm);
    }
}
