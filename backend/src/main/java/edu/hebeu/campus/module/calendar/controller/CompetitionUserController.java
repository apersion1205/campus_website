package edu.hebeu.campus.module.calendar.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.ApplicationView;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionRequest;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.service.CompetitionService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "竞赛申请（用户）")
@RestController
@RequestMapping("/api/v1/competitions/applications")
public class CompetitionUserController {

    private final CompetitionService competitionService;

    public CompetitionUserController(CompetitionService competitionService) {
        this.competitionService = competitionService;
    }

    @Operation(summary = "提交竞赛申请（待管理员审核）")
    @PostMapping
    public Result<CompetitionApplication> submit(@AuthenticationPrincipal LoginUser principal,
                                                 @Valid @RequestBody CompetitionRequest request) {
        return Result.ok(competitionService.submitApplication(principal.id(), request));
    }

    @Operation(summary = "我的竞赛申请列表")
    @GetMapping("/mine")
    public Result<List<ApplicationView>> mine(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(competitionService.listMyApplications(principal.id()));
    }
}
