package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.EventRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.EventView;
import edu.hebeu.campus.module.calendar.service.CalendarEventService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@Tag(name = "事务日历")
@RestController
@RequestMapping("/api/v1/calendar/events")
public class CalendarEventController {

    private final CalendarEventService service;

    public CalendarEventController(CalendarEventService service) {
        this.service = service;
    }

    @Operation(summary = "本人事项范围查询")
    @GetMapping
    public Result<List<EventView>> list(
            @AuthenticationPrincipal LoginUser principal,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end) {
        return Result.ok(service.listRange(principal.id(), start, end).stream().map(EventView::of).toList());
    }

    @Operation(summary = "主页待办：尚未结束的最近 N 条事项（默认 4 条）")
    @GetMapping("/upcoming")
    public Result<List<EventView>> upcoming(@AuthenticationPrincipal LoginUser principal,
                                            @RequestParam(defaultValue = "4") int limit) {
        return Result.ok(service.listUpcoming(principal.id(), limit).stream().map(EventView::of).toList());
    }

    @Operation(summary = "新增事项（考试类与已有考试时间重叠时返回 40901）")
    @PostMapping
    public Result<EventView> create(@AuthenticationPrincipal LoginUser principal,
                                    @Valid @RequestBody EventRequest request) {
        return Result.ok(EventView.of(service.create(principal.id(), request)));
    }

    @Operation(summary = "修改本人事项")
    @PutMapping("/{id}")
    public Result<EventView> update(@AuthenticationPrincipal LoginUser principal,
                                    @PathVariable Long id,
                                    @Valid @RequestBody EventRequest request) {
        return Result.ok(EventView.of(service.update(principal.id(), id, request)));
    }

    @Operation(summary = "删除本人事项")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        service.delete(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "从教务系统导入考试/补考安排（Mock 适配层），返回成功导入条数")
    @PostMapping("/import/mock")
    public Result<Integer> importMock(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(service.importExams(principal.id()));
    }
}
