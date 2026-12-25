package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.ApplicationView;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionTypeRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.ReviewRequest;
import edu.hebeu.campus.module.calendar.entity.Competition;
import edu.hebeu.campus.module.calendar.entity.CompetitionType;
import edu.hebeu.campus.module.calendar.service.CompetitionService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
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

import java.util.List;

@Tag(name = "管理-竞赛")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminCompetitionController {

    private final CompetitionService competitionService;

    public AdminCompetitionController(CompetitionService competitionService) {
        this.competitionService = competitionService;
    }

    // ---------- 竞赛类型 ----------

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "全部竞赛类型（含停用）")
    @GetMapping("/competition-types")
    public Result<List<CompetitionType>> types() {
        return Result.ok(competitionService.listTypes(false));
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "新增竞赛类型")
    @PostMapping("/competition-types")
    public Result<CompetitionType> createType(@Valid @RequestBody CompetitionTypeRequest request) {
        return Result.ok(competitionService.createType(request));
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "修改竞赛类型")
    @PutMapping("/competition-types/{id}")
    public Result<CompetitionType> updateType(@PathVariable Long id, @Valid @RequestBody CompetitionTypeRequest request) {
        return Result.ok(competitionService.updateType(id, request));
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "删除竞赛类型")
    @DeleteMapping("/competition-types/{id}")
    public Result<Void> deleteType(@PathVariable Long id) {
        competitionService.deleteType(id);
        return Result.ok();
    }

    // ---------- 竞赛 ----------

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "全部竞赛（含已下架，管理端）")
    @GetMapping("/competitions")
    public Result<List<CalendarDtos.CompetitionView>> listAll() {
        return Result.ok(competitionService.listAll());
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "发布竞赛")
    @PostMapping("/competitions")
    public Result<Competition> create(@Valid @RequestBody CompetitionRequest request) {
        return Result.ok(competitionService.create(request));
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "修改竞赛")
    @PutMapping("/competitions/{id}")
    public Result<Competition> update(@PathVariable Long id, @Valid @RequestBody CompetitionRequest request) {
        return Result.ok(competitionService.update(id, request));
    }

    @PreAuthorize("hasAuthority('competition:manage')")
    @Operation(summary = "删除竞赛")
    @DeleteMapping("/competitions/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        competitionService.delete(id);
        return Result.ok();
    }

    // ---------- 竞赛申请审核 ----------

    @PreAuthorize("hasAuthority('competition:review')")
    @Operation(summary = "竞赛申请列表（可按状态筛选）")
    @GetMapping("/competition-applications")
    public Result<List<ApplicationView>> applications(@RequestParam(required = false) String status) {
        return Result.ok(competitionService.listApplications(status));
    }

    @PreAuthorize("hasAuthority('competition:review')")
    @Operation(summary = "批准竞赛申请（自动生成已发布竞赛）")
    @PostMapping("/competition-applications/{id}/approve")
    public Result<Competition> approve(@PathVariable Long id,
                                       @RequestBody(required = false) @Valid ReviewRequest request,
                                       @AuthenticationPrincipal LoginUser principal) {
        String remark = request == null ? null : request.remark();
        return Result.ok(competitionService.approve(id, principal.id(), remark));
    }

    @PreAuthorize("hasAuthority('competition:review')")
    @Operation(summary = "驳回竞赛申请")
    @PostMapping("/competition-applications/{id}/reject")
    public Result<Void> reject(@PathVariable Long id,
                               @RequestBody(required = false) @Valid ReviewRequest request,
                               @AuthenticationPrincipal LoginUser principal) {
        competitionService.reject(id, principal.id(), request == null ? null : request.remark());
        return Result.ok();
    }
}
