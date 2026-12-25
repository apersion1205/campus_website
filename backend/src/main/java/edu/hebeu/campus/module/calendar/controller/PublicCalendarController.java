package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionView;
import edu.hebeu.campus.module.calendar.entity.CompetitionType;
import edu.hebeu.campus.module.calendar.entity.SchoolCalendar;
import edu.hebeu.campus.module.calendar.service.CompetitionService;
import edu.hebeu.campus.module.calendar.service.SchoolCalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Tag(name = "公共-日历与竞赛")
@RestController
@RequestMapping("/api/v1/public")
public class PublicCalendarController {

    private final SchoolCalendarService schoolCalendarService;
    private final CompetitionService competitionService;

    public PublicCalendarController(SchoolCalendarService schoolCalendarService, CompetitionService competitionService) {
        this.schoolCalendarService = schoolCalendarService;
        this.competitionService = competitionService;
    }

    @Operation(summary = "校历（假期/调休工作日）范围查询")
    @GetMapping("/calendar/school")
    public Result<List<SchoolCalendar>> schoolCalendar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        LocalDate from = start != null ? start : LocalDate.now().withDayOfYear(1);
        LocalDate to = end != null ? end : from.plusYears(1);
        return Result.ok(schoolCalendarService.listRange(from, to));
    }

    @Operation(summary = "启用的竞赛类型")
    @GetMapping("/competition-types")
    public Result<List<CompetitionType>> competitionTypes() {
        return Result.ok(competitionService.listTypes(true));
    }

    @Operation(summary = "已发布竞赛列表（可按时间范围与类型筛选）")
    @GetMapping("/competitions")
    public Result<List<CompetitionView>> competitions(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end,
            @RequestParam(required = false) Long typeId) {
        return Result.ok(competitionService.listPublished(start, end, typeId));
    }
}
