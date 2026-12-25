package edu.hebeu.campus.module.calendar.dto;

import edu.hebeu.campus.module.calendar.entity.CalendarEvent;
import edu.hebeu.campus.module.calendar.entity.Competition;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.entity.CourseSchedule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 日历与竞赛模块的请求/响应 DTO 集合。
 */
public final class CalendarDtos {

    private CalendarDtos() {
    }

    // ---------- 校历 ----------

    public record HolidayItem(
            @NotNull(message = "日期不能为空") LocalDate date,
            @NotBlank(message = "类型不能为空") @Pattern(regexp = "HOLIDAY|WORKDAY", message = "类型只能是 HOLIDAY 或 WORKDAY") String dayType,
            @Size(max = 64) String name,
            @Size(max = 255) String remark) {
    }

    public record HolidayBatchRequest(
            @NotEmpty(message = "至少提供一天") @Valid List<HolidayItem> items) {
    }

    // ---------- 事务日历 ----------

    public record EventRequest(
            @NotBlank(message = "名称不能为空") @Size(max = 128) String title,
            @NotBlank(message = "类型不能为空") @Pattern(regexp = "EXAM|MAKEUP|CUSTOM", message = "类型只能是 EXAM/MAKEUP/CUSTOM") String eventType,
            @NotNull(message = "开始时间不能为空") LocalDateTime startTime,
            @NotNull(message = "结束时间不能为空") LocalDateTime endTime,
            @Size(max = 128) String location,
            @Size(max = 255) String remark) {
    }

    public record EventView(Long id, String title, String eventType, LocalDateTime startTime, LocalDateTime endTime,
                            String location, String remark, String source, String jwEventId) {
        public static EventView of(CalendarEvent e) {
            return new EventView(e.getId(), e.getTitle(), e.getEventType(), e.getStartTime(), e.getEndTime(),
                    e.getLocation(), e.getRemark(), e.getSource(), e.getJwEventId());
        }
    }

    // ---------- 课程表 ----------

    public record CourseRequest(
            @NotBlank(message = "课程名不能为空") @Size(max = 128) String name,
            @Size(max = 64) String teacher,
            @Size(max = 128) String location,
            @NotNull(message = "星期不能为空") @Min(value = 1, message = "星期为 1-7") @Max(value = 7, message = "星期为 1-7") Integer weekday,
            @NotNull @Min(value = 1, message = "节次为 1-14") @Max(value = 14, message = "节次为 1-14") Integer startSection,
            @NotNull @Min(value = 1, message = "节次为 1-14") @Max(value = 14, message = "节次为 1-14") Integer endSection,
            @Min(value = 1, message = "周次为 1-30") @Max(value = 30, message = "周次为 1-30") Integer startWeek,
            @Min(value = 1, message = "周次为 1-30") @Max(value = 30, message = "周次为 1-30") Integer endWeek,
            @Pattern(regexp = "ALL|ODD|EVEN", message = "单双周只能是 ALL/ODD/EVEN") String weekType,
            @DecimalMin(value = "0.0", message = "学分为 0-50") @DecimalMax(value = "50.0", message = "学分为 0-50") BigDecimal credit,
            @Pattern(regexp = "EXAM|ASSESS|OTHER|UNDECIDED", message = "考察形式只能是 EXAM/ASSESS/OTHER/UNDECIDED") String assessmentType,
            @Min(value = 0, message = "课时为 0-1000") @Max(value = 1000, message = "课时为 0-1000") Integer hours) {
    }

    public record CourseView(Long id, String name, String teacher, String location, Integer weekday,
                             Integer startSection, Integer endSection, Integer startWeek, Integer endWeek,
                             String weekType, BigDecimal credit, String assessmentType, Integer hours,
                             String source, String jwCourseId) {
        public static CourseView of(CourseSchedule c) {
            return new CourseView(c.getId(), c.getName(), c.getTeacher(), c.getLocation(), c.getWeekday(),
                    c.getStartSection(), c.getEndSection(), c.getStartWeek(), c.getEndWeek(), c.getWeekType(),
                    c.getCredit(), c.getAssessmentType(), c.getHours(), c.getSource(), c.getJwCourseId());
        }
    }

    // ---------- 竞赛 ----------

    public record CompetitionRequest(
            @NotBlank(message = "竞赛名称不能为空") @Size(max = 128) String title,
            @NotNull(message = "竞赛类型不能为空") Long typeId,
            @Size(max = 5000) String description,
            @NotNull(message = "开始时间不能为空") LocalDateTime startTime,
            @NotNull(message = "结束时间不能为空") LocalDateTime endTime,
            @Size(max = 128) String location,
            @Pattern(regexp = "^$|^https?://.+", message = "报名链接必须以 http:// 或 https:// 开头") @Size(max = 512) String registerUrl) {
    }

    public record CompetitionTypeRequest(
            @NotBlank(message = "类型名称不能为空") @Size(max = 32) String name,
            @Pattern(regexp = "^$|^#[0-9a-fA-F]{6}$", message = "颜色格式为 #RRGGBB") String color,
            Integer sortOrder,
            Boolean enabled) {
    }

    public record ReviewRequest(@Size(max = 255) String remark) {
    }

    public record CompetitionView(Long id, String title, Long typeId, String typeName, String typeColor,
                                  String description, LocalDateTime startTime, LocalDateTime endTime,
                                  String location, String registerUrl, String source, String status) {
        public static CompetitionView of(Competition c, String typeName, String typeColor) {
            return new CompetitionView(c.getId(), c.getTitle(), c.getTypeId(), typeName, typeColor, c.getDescription(),
                    c.getStartTime(), c.getEndTime(), c.getLocation(), c.getRegisterUrl(), c.getSource(), c.getStatus());
        }
    }

    public record ApplicationView(Long id, String title, Long typeId, String typeName, String typeColor,
                                  String description, LocalDateTime startTime, LocalDateTime endTime,
                                  String location, String registerUrl, Long applicantId, String applicantNickname,
                                  String status, String reviewRemark, LocalDateTime reviewedAt,
                                  Long competitionId, LocalDateTime createdAt) {
        public static ApplicationView of(CompetitionApplication a, String typeName, String typeColor, String applicantNickname) {
            return new ApplicationView(a.getId(), a.getTitle(), a.getTypeId(), typeName, typeColor, a.getDescription(),
                    a.getStartTime(), a.getEndTime(), a.getLocation(), a.getRegisterUrl(), a.getApplicantId(),
                    applicantNickname, a.getStatus(), a.getReviewRemark(), a.getReviewedAt(), a.getCompetitionId(),
                    a.getCreatedAt());
        }
    }
}
