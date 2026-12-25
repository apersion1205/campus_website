package edu.hebeu.campus.module.calendar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.EventRequest;
import edu.hebeu.campus.module.calendar.entity.CalendarEvent;
import edu.hebeu.campus.module.calendar.mapper.CalendarEventMapper;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 事务日历事项：手动增删改、考试时间冲突检测、教务考试导入（幂等）。
 */
@Service
public class CalendarEventService {

    public static final String TYPE_EXAM = "EXAM";
    public static final String TYPE_MAKEUP = "MAKEUP";
    public static final String TYPE_CUSTOM = "CUSTOM";
    private static final Set<String> EXAM_TYPES = Set.of(TYPE_EXAM, TYPE_MAKEUP);
    public static final String SOURCE_MANUAL = "MANUAL";
    public static final String SOURCE_JW_IMPORT = "JW_IMPORT";

    private final CalendarEventMapper mapper;
    private final JwAdapter jwAdapter;

    public CalendarEventService(CalendarEventMapper mapper, JwAdapter jwAdapter) {
        this.mapper = mapper;
        this.jwAdapter = jwAdapter;
    }

    public List<CalendarEvent> listRange(Long userId, LocalDateTime start, LocalDateTime end) {
        return mapper.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, userId)
                .ge(CalendarEvent::getStartTime, start)
                .le(CalendarEvent::getStartTime, end)
                .orderByAsc(CalendarEvent::getStartTime, CalendarEvent::getId));
    }

    /** 主页待办：按开始时间升序取尚未结束的最近 limit 条事项 */
    public List<CalendarEvent> listUpcoming(Long userId, int limit) {
        int size = Math.min(Math.max(limit, 1), 20);
        return mapper.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, userId)
                .ge(CalendarEvent::getEndTime, LocalDateTime.now())
                .orderByAsc(CalendarEvent::getStartTime, CalendarEvent::getId)
                .last("LIMIT " + size));
    }

    @Transactional
    public CalendarEvent create(Long userId, EventRequest request) {
        validateRange(request.startTime(), request.endTime());
        checkExamConflict(userId, null, request.eventType(), request.startTime(), request.endTime());
        CalendarEvent event = new CalendarEvent();
        event.setUserId(userId);
        apply(event, request);
        event.setSource(SOURCE_MANUAL);
        mapper.insert(event);
        return event;
    }

    @Transactional
    public CalendarEvent update(Long userId, Long id, EventRequest request) {
        CalendarEvent event = requireOwned(userId, id);
        validateRange(request.startTime(), request.endTime());
        checkExamConflict(userId, id, request.eventType(), request.startTime(), request.endTime());
        apply(event, request);
        mapper.updateById(event);
        return event;
    }

    public void delete(Long userId, Long id) {
        requireOwned(userId, id);
        mapper.deleteById(id);
    }

    /**
     * 从教务适配层导入考试/补考安排：按 (user_id, jw_event_id) 幂等更新，考试时间冲突的事项会被跳过并计数。
     *
     * @return 成功导入（新增或更新）的事项数
     */
    @Transactional
    public int importExams(Long userId) {
        List<JwExam> exams = jwAdapter.fetchExams(userId);
        int imported = 0;
        for (JwExam exam : exams) {
            if (exam.startTime() == null || exam.endTime() == null || !exam.endTime().isAfter(exam.startTime())) {
                continue;
            }
            CalendarEvent existing = mapper.selectOne(Wrappers.<CalendarEvent>lambdaQuery()
                    .eq(CalendarEvent::getUserId, userId)
                    .eq(CalendarEvent::getJwEventId, exam.jwId())
                    .last("LIMIT 1"));
            try {
                checkExamConflict(userId, existing == null ? null : existing.getId(),
                        exam.eventType(), exam.startTime(), exam.endTime());
            } catch (BusinessException conflict) {
                continue;
            }
            if (existing == null) {
                CalendarEvent event = new CalendarEvent();
                event.setUserId(userId);
                event.setTitle(exam.title());
                event.setEventType(exam.eventType());
                event.setStartTime(exam.startTime());
                event.setEndTime(exam.endTime());
                event.setLocation(exam.location());
                event.setRemark(exam.remark());
                event.setSource(SOURCE_JW_IMPORT);
                event.setJwEventId(exam.jwId());
                mapper.insert(event);
            } else {
                existing.setTitle(exam.title());
                existing.setEventType(exam.eventType());
                existing.setStartTime(exam.startTime());
                existing.setEndTime(exam.endTime());
                existing.setLocation(exam.location());
                existing.setRemark(exam.remark());
                existing.setSource(SOURCE_JW_IMPORT);
                mapper.updateById(existing);
            }
            imported++;
        }
        return imported;
    }

    private void validateRange(LocalDateTime start, LocalDateTime end) {
        if (!end.isAfter(start)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    /**
     * 仅考试/补考类事项参与冲突检测：同一用户、类型为 EXAM/MAKEUP、时间区间重叠即冲突（半开区间）。
     */
    private void checkExamConflict(Long userId, Long excludeId, String eventType, LocalDateTime start, LocalDateTime end) {
        if (!EXAM_TYPES.contains(eventType)) {
            return;
        }
        List<CalendarEvent> conflicts = mapper.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, userId)
                .in(CalendarEvent::getEventType, EXAM_TYPES)
                .lt(CalendarEvent::getStartTime, end)
                .gt(CalendarEvent::getEndTime, start)
                .ne(excludeId != null, CalendarEvent::getId, excludeId)
                .last("LIMIT 1"));
        if (!conflicts.isEmpty()) {
            throw new BusinessException(ErrorCode.CONFLICT, "同一时间已安排考试：" + conflicts.get(0).getTitle());
        }
    }

    private CalendarEvent requireOwned(Long userId, Long id) {
        CalendarEvent event = mapper.selectById(id);
        if (event == null || !event.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "事项不存在");
        }
        return event;
    }

    private void apply(CalendarEvent event, EventRequest request) {
        event.setTitle(request.title().trim());
        event.setEventType(request.eventType());
        event.setStartTime(request.startTime());
        event.setEndTime(request.endTime());
        event.setLocation(request.location());
        event.setRemark(request.remark());
    }
}
