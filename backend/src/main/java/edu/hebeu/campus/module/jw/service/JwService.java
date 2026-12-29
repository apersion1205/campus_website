package edu.hebeu.campus.module.jw.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.service.CalendarEventService;
import edu.hebeu.campus.module.calendar.service.CourseScheduleService;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwStatus;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwTerm;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;
import edu.hebeu.campus.module.jw.entity.JwSession;
import edu.hebeu.campus.module.jw.mapper.JwSessionMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 教务查询服务：统一封装成绩/课表/考试查询、账号绑定、自动更新开关与导入课表/事务日历。
 */
@Service
public class JwService {

    private static final Logger log = LoggerFactory.getLogger(JwService.class);

    private final JwAdapter adapter;
    private final JwSessionMapper sessionMapper;
    private final SysUserMapper userMapper;
    private final CalendarEventService calendarEventService;
    private final CourseScheduleService courseScheduleService;

    public JwService(JwAdapter adapter,
                     JwSessionMapper sessionMapper,
                     SysUserMapper userMapper,
                     CalendarEventService calendarEventService,
                     CourseScheduleService courseScheduleService) {
        this.adapter = adapter;
        this.sessionMapper = sessionMapper;
        this.userMapper = userMapper;
        this.calendarEventService = calendarEventService;
        this.courseScheduleService = courseScheduleService;
    }

    /**
     * 当前学年学期：8 月—次年 1 月为第一学期（xqm=3），其余为第二学期（xqm=12）。
     */
    public static int[] currentTerm(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();
        if (month >= 8) {
            return new int[]{year, 3};
        }
        if (month == 1) {
            return new int[]{year - 1, 3};
        }
        return new int[]{year - 1, 12};
    }

    public JwTerm currentTerm() {
        int[] term = currentTerm(LocalDate.now());
        return new JwTerm(term[0], term[1], ZfV9Parser.termName(term[0], term[1]));
    }

    public JwStatus status(Long userId) {
        JwSession session = findSession(userId);
        boolean bound = adapter.isBound(userId);
        boolean autoSync = session != null && session.getAutoSync() != null && session.getAutoSync() == 1;
        return new JwStatus(adapter.code(), bound, autoSync,
                session == null ? null : session.getLastSyncAt(),
                session == null ? null : session.getExpireAt(), currentTerm());
    }

    public void bind(Long userId, String username, String password) {
        String account = username == null ? "" : username.trim();
        if (account.isEmpty()) {
            SysUser user = userMapper.selectById(userId);
            account = user == null || user.getStudentNo() == null ? "" : user.getStudentNo();
        }
        if (account.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少教务账号（当前账号未绑定学号），请手动填写");
        }
        adapter.bind(userId, account, password);
    }

    public void unbind(Long userId) {
        adapter.unbind(userId);
    }

    public JwStatus setAutoSync(Long userId, boolean enabled) {
        if (!adapter.isBound(userId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请先绑定教务账号后再开启自动更新");
        }
        JwSession session = findSession(userId);
        if (session == null) {
            session = new JwSession();
            session.setUserId(userId);
            session.setAdapter(adapter.code());
            session.setAutoSync(enabled ? 1 : 0);
            sessionMapper.insert(session);
        } else {
            session.setAutoSync(enabled ? 1 : 0);
            sessionMapper.updateById(session);
        }
        return status(userId);
    }

    public List<JwGrade> grades(Long userId, Integer xnm, Integer xqm) {
        return grades(userId, xnm, xqm, null);
    }

    /**
     * 成绩查询，支持按成绩排序：sort 取值 default（默认顺序）/ score_desc（成绩从高到低）/ score_asc（成绩从低到高）。
     * 真实教务按其排序参数返回，同时在本地按数值成绩兜底排序（"优秀/良好/中等/及格/不及格"按等级折算）。
     */
    public List<JwGrade> grades(Long userId, Integer xnm, Integer xqm, String sort) {
        checkTerm(xnm, xqm);
        String order = normalizeGradeSort(sort);
        List<JwGrade> list;
        if (order == null) {
            list = xnm == null ? adapter.fetchGrades(userId) : adapter.fetchGrades(userId, xnm, xqm);
        } else {
            list = xnm == null
                    ? adapter.fetchGrades(userId, null, null, "cj", order)
                    : adapter.fetchGrades(userId, xnm, xqm, "cj", order);
        }
        if (order == null) {
            return list;
        }
        List<JwGrade> sorted = new java.util.ArrayList<>(list);
        java.util.Comparator<JwGrade> comparator = java.util.Comparator.comparingDouble(g -> scoreValue(g.score()));
        if ("desc".equals(order)) {
            comparator = comparator.reversed();
        }
        sorted.sort(comparator);
        return sorted;
    }

    private static String normalizeGradeSort(String sort) {
        if (sort == null || sort.isBlank() || "default".equalsIgnoreCase(sort)) {
            return null;
        }
        return switch (sort.trim().toLowerCase()) {
            case "score_desc", "desc" -> "desc";
            case "score_asc", "asc" -> "asc";
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST, "排序参数不合法（可选 score_desc / score_asc）");
        };
    }

    private static double scoreValue(String score) {
        if (score == null || score.isBlank()) {
            return Double.NEGATIVE_INFINITY;
        }
        String value = score.trim();
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ignored) {
            // 等级制成绩折算
        }
        if (value.contains("优秀")) {
            return 95;
        }
        if (value.contains("良好")) {
            return 85;
        }
        if (value.contains("中等")) {
            return 75;
        }
        if (value.contains("及格")) {
            return 65;
        }
        if (value.contains("不及格")) {
            return 50;
        }
        return Double.NEGATIVE_INFINITY;
    }

    public List<JwCourse> timetable(Long userId, Integer xnm, Integer xqm) {
        checkTerm(xnm, xqm);
        return xnm == null ? adapter.fetchTimetable(userId) : adapter.fetchTimetable(userId, xnm, xqm);
    }

    public List<JwExam> exams(Long userId, Integer xnm, Integer xqm) {
        checkTerm(xnm, xqm);
        return xnm == null ? adapter.fetchExams(userId) : adapter.fetchExams(userId, xnm, xqm);
    }

    /**
     * 查询教务学籍信息（姓名、学号、学院、专业、班级等），并把姓名/学院/专业同步到站内用户资料。
     */
    public JwStudentProfile profile(Long userId) {
        JwStudentProfile profile = adapter.fetchProfile(userId);
        if (profile == null) {
            return null;
        }
        boolean hasRealName = profile.name() != null && !profile.name().isBlank();
        boolean hasCollege = profile.college() != null && !profile.college().isBlank();
        boolean hasMajor = profile.major() != null && !profile.major().isBlank();
        if (userMapper.selectById(userId) != null && (hasRealName || hasCollege || hasMajor)) {
            var update = Wrappers.<SysUser>lambdaUpdate().eq(SysUser::getId, userId);
            if (hasRealName) {
                update.set(SysUser::getRealName, profile.name().trim());
            }
            if (hasCollege) {
                update.set(SysUser::getCollege, profile.college().trim());
            }
            if (hasMajor) {
                update.set(SysUser::getMajor, profile.major().trim());
            }
            userMapper.update(null, update);
        }
        return profile;
    }

    public int importExams(Long userId) {
        int imported = calendarEventService.importExams(userId);
        touchLastSync(userId);
        return imported;
    }

    public int importTimetable(Long userId) {
        int imported = courseScheduleService.importCourses(userId);
        touchLastSync(userId);
        return imported;
    }

    /**
     * 定时任务调用：为开启自动更新的用户同步考试安排，单个用户失败不影响其他用户。
     */
    public int autoSyncAll() {
        List<JwSession> sessions = sessionMapper.selectList(Wrappers.<JwSession>lambdaQuery()
                .eq(JwSession::getAdapter, adapter.code())
                .eq(JwSession::getAutoSync, 1));
        int synced = 0;
        for (JwSession session : sessions) {
            try {
                importExams(session.getUserId());
                synced++;
            } catch (Exception ex) {
                log.warn("教务考试自动同步失败 userId={}: {}", session.getUserId(), ex.getMessage());
            }
        }
        return synced;
    }

    private void checkTerm(Integer xnm, Integer xqm) {
        if (xnm == null && xqm == null) {
            return;
        }
        if (xnm == null || xqm == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "学年与学期参数需同时提供");
        }
        if (xnm < 2000 || xnm > 2100 || (xqm != 3 && xqm != 12 && xqm != 16)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "学年学期参数不合法");
        }
    }

    private void touchLastSync(Long userId) {
        JwSession session = findSession(userId);
        if (session != null) {
            session.setLastSyncAt(LocalDateTime.now());
            sessionMapper.updateById(session);
        }
    }

    private JwSession findSession(Long userId) {
        return sessionMapper.selectOne(Wrappers.<JwSession>lambdaQuery()
                .eq(JwSession::getUserId, userId)
                .eq(JwSession::getAdapter, adapter.code()));
    }
}
