package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CourseRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CourseView;
import edu.hebeu.campus.module.calendar.service.CourseScheduleService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "课程表")
@RestController
@RequestMapping("/api/v1/calendar/courses")
public class CourseScheduleController {

    private final CourseScheduleService service;

    public CourseScheduleController(CourseScheduleService service) {
        this.service = service;
    }

    @Operation(summary = "本人课程列表")
    @GetMapping
    public Result<List<CourseView>> list(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(service.list(principal.id()).stream().map(CourseView::of).toList());
    }

    @Operation(summary = "手动添加课程")
    @PostMapping
    public Result<CourseView> create(@AuthenticationPrincipal LoginUser principal,
                                     @Valid @RequestBody CourseRequest request) {
        return Result.ok(CourseView.of(service.create(principal.id(), request)));
    }

    @Operation(summary = "修改本人课程")
    @PutMapping("/{id}")
    public Result<CourseView> update(@AuthenticationPrincipal LoginUser principal,
                                     @PathVariable Long id,
                                     @Valid @RequestBody CourseRequest request) {
        return Result.ok(CourseView.of(service.update(principal.id(), id, request)));
    }

    @Operation(summary = "删除本人课程")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        service.delete(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "从教务系统导入课程表（Mock 适配层），返回导入条数")
    @PostMapping("/import/mock")
    public Result<Integer> importMock(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(service.importCourses(principal.id()));
    }
}
