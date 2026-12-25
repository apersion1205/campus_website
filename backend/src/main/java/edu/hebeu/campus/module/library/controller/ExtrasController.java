package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeRequest;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeSourceRequest;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.PlatformRequest;
import edu.hebeu.campus.module.library.entity.LearningPlatform;
import edu.hebeu.campus.module.library.entity.Notice;
import edu.hebeu.campus.module.library.entity.NoticeSource;
import edu.hebeu.campus.module.library.service.NoticeService;
import edu.hebeu.campus.module.library.service.PlatformService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "学习平台与通知公告")
@RestController
public class ExtrasController {

    private final PlatformService platformService;
    private final NoticeService noticeService;

    public ExtrasController(PlatformService platformService, NoticeService noticeService) {
        this.platformService = platformService;
        this.noticeService = noticeService;
    }

    // ---------- 公开 ----------

    @Operation(summary = "学习平台列表（公开）")
    @GetMapping("/api/v1/public/platforms")
    public Result<List<LearningPlatform>> publicPlatforms() {
        return Result.ok(platformService.listApproved());
    }

    @Operation(summary = "通知公告列表（公开，按发布时间倒序，可按来源筛选）")
    @GetMapping("/api/v1/public/notices")
    public Result<PageResult<Notice>> publicNotices(@RequestParam(required = false) String category,
                                                    @RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size) {
        return Result.ok(noticeService.listPublic(category, page, size));
    }

    @Operation(summary = "通知公告详情（公开）")
    @GetMapping("/api/v1/public/notices/{id}")
    public Result<Notice> publicNoticeDetail(@PathVariable Long id) {
        return Result.ok(noticeService.detailPublic(id));
    }

    // ---------- 用户 ----------

    @Operation(summary = "申请添加学习平台")
    @PostMapping("/api/v1/platforms/applications")
    public Result<LearningPlatform> applyPlatform(@AuthenticationPrincipal LoginUser principal,
                                                  @Valid @RequestBody PlatformRequest request) {
        return Result.ok(platformService.submit(principal.id(), request));
    }

    @Operation(summary = "我的学习平台申请")
    @GetMapping("/api/v1/platforms/applications/mine")
    public Result<List<LearningPlatform>> myPlatformApplications(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(platformService.mine(principal.id()));
    }

    // ---------- 管理端：学习平台 ----------

    @PreAuthorize("hasAuthority('platform:review')")
    @Operation(summary = "学习平台列表（管理端，可按状态筛选）")
    @GetMapping("/api/v1/admin/platforms")
    public Result<List<LearningPlatform>> adminPlatforms(@RequestParam(required = false) String status) {
        return Result.ok(platformService.listForAdmin(status));
    }

    @PreAuthorize("hasAuthority('platform:review')")
    @PostMapping("/api/v1/admin/platforms/{id}/approve")
    public Result<LearningPlatform> approvePlatform(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(platformService.approve(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('platform:review')")
    @PostMapping("/api/v1/admin/platforms/{id}/reject")
    public Result<LearningPlatform> rejectPlatform(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(platformService.reject(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('platform:review')")
    @PostMapping("/api/v1/admin/platforms/{id}/hide")
    public Result<LearningPlatform> hidePlatform(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(platformService.hide(id, principal.id()));
    }

    // ---------- 管理端：通知公告 ----------

    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "通知列表（管理端，可按状态/来源/标题筛选）")
    @GetMapping("/api/v1/admin/notices")
    public Result<PageResult<Notice>> adminNotices(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String category,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        return Result.ok(noticeService.listForAdmin(status, category, keyword, page, size));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "手动发布通知（直接发布）")
    @PostMapping("/api/v1/admin/notices")
    public Result<Notice> createNotice(@Valid @RequestBody NoticeRequest request, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(noticeService.manualCreate(request, principal.id()));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @PutMapping("/api/v1/admin/notices/{id}")
    public Result<Notice> updateNotice(@PathVariable Long id, @Valid @RequestBody NoticeRequest request) {
        return Result.ok(noticeService.update(id, request));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @DeleteMapping("/api/v1/admin/notices/{id}")
    public Result<Void> deleteNotice(@PathVariable Long id) {
        noticeService.delete(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @PostMapping("/api/v1/admin/notices/{id}/approve")
    public Result<Notice> approveNotice(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(noticeService.approve(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @PostMapping("/api/v1/admin/notices/{id}/ignore")
    public Result<Notice> ignoreNotice(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(noticeService.ignore(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @PostMapping("/api/v1/admin/notices/{id}/hide")
    public Result<Notice> hideNotice(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(noticeService.hide(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "立即执行一次通知爬取，返回新增待审核条数")
    @PostMapping("/api/v1/admin/notices/crawl")
    public Result<Map<String, Integer>> crawlNotices() {
        int count = noticeService.crawlNow();
        return Result.ok(Map.of("added", count));
    }

    // ---------- 管理端：通知来源 ----------

    @PreAuthorize("hasAuthority('notice:source:manage')")
    @GetMapping("/api/v1/admin/notice-sources")
    public Result<List<NoticeSource>> sources() {
        return Result.ok(noticeService.listSources());
    }

    @PreAuthorize("hasAuthority('notice:source:manage')")
    @PostMapping("/api/v1/admin/notice-sources")
    public Result<NoticeSource> createSource(@Valid @RequestBody NoticeSourceRequest request) {
        return Result.ok(noticeService.createSource(request));
    }

    @PreAuthorize("hasAuthority('notice:source:manage')")
    @PutMapping("/api/v1/admin/notice-sources/{id}")
    public Result<NoticeSource> updateSource(@PathVariable Long id, @Valid @RequestBody NoticeSourceRequest request) {
        return Result.ok(noticeService.updateSource(id, request));
    }

    @PreAuthorize("hasAuthority('notice:source:manage')")
    @DeleteMapping("/api/v1/admin/notice-sources/{id}")
    public Result<Void> deleteSource(@PathVariable Long id) {
        noticeService.deleteSource(id);
        return Result.ok();
    }
}
