package edu.hebeu.campus.module.jw.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwAutoSyncRequest;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwBindRequest;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwImportResult;
import edu.hebeu.campus.module.jw.dto.JwApiDtos.JwStatus;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;
import edu.hebeu.campus.module.jw.service.JwService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "教务查询")
@RestController
@RequestMapping("/api/v1/jw")
public class JwController {

    private final JwService jwService;

    public JwController(JwService jwService) {
        this.jwService = jwService;
    }

    @Operation(summary = "教务适配层状态与当前用户绑定状态")
    @GetMapping("/status")
    public Result<JwStatus> status(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(jwService.status(principal.id()));
    }

    @Operation(summary = "绑定教务账号（仅正方 V9 真实模式；密码不落库）")
    @PostMapping("/bind")
    public Result<JwStatus> bind(@AuthenticationPrincipal LoginUser principal, @Valid @RequestBody JwBindRequest request) {
        jwService.bind(principal.id(), request.username(), request.password());
        return Result.ok(jwService.status(principal.id()));
    }

    @Operation(summary = "解除教务账号绑定")
    @DeleteMapping("/bind")
    public Result<JwStatus> unbind(@AuthenticationPrincipal LoginUser principal) {
        jwService.unbind(principal.id());
        return Result.ok(jwService.status(principal.id()));
    }

    @Operation(summary = "开启/关闭考试安排每日自动更新")
    @PutMapping("/auto-sync")
    public Result<JwStatus> autoSync(@AuthenticationPrincipal LoginUser principal,
                                     @Valid @RequestBody JwAutoSyncRequest request) {
        return Result.ok(jwService.setAutoSync(principal.id(), request.enabled()));
    }

    @Operation(summary = "成绩查询（默认当前学期；xnm 学年起始年、xqm 学期 3/12/16；sort=score_desc/score_asc 按成绩排序）")
    @GetMapping("/grades")
    public Result<List<JwGrade>> grades(@AuthenticationPrincipal LoginUser principal,
                                        @RequestParam(required = false) Integer xnm,
                                        @RequestParam(required = false) Integer xqm,
                                        @RequestParam(required = false) String sort) {
        return Result.ok(jwService.grades(principal.id(), xnm, xqm, sort));
    }

    @Operation(summary = "课表查询（默认当前学期）")
    @GetMapping("/timetable")
    public Result<List<JwCourse>> timetable(@AuthenticationPrincipal LoginUser principal,
                                            @RequestParam(required = false) Integer xnm,
                                            @RequestParam(required = false) Integer xqm) {
        return Result.ok(jwService.timetable(principal.id(), xnm, xqm));
    }

    @Operation(summary = "考试安排查询（默认当前学期）")
    @GetMapping("/exams")
    public Result<List<JwExam>> exams(@AuthenticationPrincipal LoginUser principal,
                                      @RequestParam(required = false) Integer xnm,
                                      @RequestParam(required = false) Integer xqm) {
        return Result.ok(jwService.exams(principal.id(), xnm, xqm));
    }

    @Operation(summary = "教务学籍信息（姓名、学号、学院、专业、班级等，自动同步到个人资料）")
    @GetMapping("/profile")
    public Result<JwStudentProfile> profile(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(jwService.profile(principal.id()));
    }

    @Operation(summary = "导入考试安排到事务日历（幂等，冲突跳过）")
    @PostMapping("/import/exams")
    public Result<JwImportResult> importExams(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(new JwImportResult(jwService.importExams(principal.id())));
    }

    @Operation(summary = "导入课表到我的课程表（幂等覆盖）")
    @PostMapping("/import/timetable")
    public Result<JwImportResult> importTimetable(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(new JwImportResult(jwService.importTimetable(principal.id())));
    }
}
