package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.HolidayBatchRequest;
import edu.hebeu.campus.module.calendar.entity.SchoolCalendar;
import edu.hebeu.campus.module.calendar.service.SchoolCalendarService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "管理-校历")
@RestController
@RequestMapping("/api/v1/admin/calendar/holidays")
@PreAuthorize("hasAuthority('calendar:holiday:manage')")
public class AdminCalendarController {

    private final SchoolCalendarService schoolCalendarService;

    public AdminCalendarController(SchoolCalendarService schoolCalendarService) {
        this.schoolCalendarService = schoolCalendarService;
    }

    @Operation(summary = "校历记录范围查询")
    @GetMapping
    public Result<List<SchoolCalendar>> list(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return Result.ok(schoolCalendarService.listRange(start, end));
    }

    @Operation(summary = "批量新增/修改假期与调休（按日期覆盖）")
    @PostMapping("/batch")
    public Result<Integer> batch(@Valid @RequestBody HolidayBatchRequest request,
                                 @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(schoolCalendarService.batchUpsert(request.items(), principal.id()));
    }

    @Operation(summary = "删除某天的校历标记")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        schoolCalendarService.delete(id);
        return Result.ok();
    }
}
