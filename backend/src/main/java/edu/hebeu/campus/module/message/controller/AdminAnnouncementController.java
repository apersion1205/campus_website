package edu.hebeu.campus.module.message.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementRequest;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementView;
import edu.hebeu.campus.module.message.service.AnnouncementService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "站内信与公告（管理端）")
@RestController
@RequestMapping("/api/v1/admin/announcements")
public class AdminAnnouncementController {

    private final AnnouncementService announcementService;

    public AdminAnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @PreAuthorize("hasAuthority('announcement:publish')")
    @Operation(summary = "公告列表（含已读人数统计）")
    @GetMapping
    public Result<PageResult<AnnouncementView>> list(@RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "10") long size) {
        return Result.ok(announcementService.pageForAdmin(page, size));
    }

    @PreAuthorize("hasAuthority('announcement:publish')")
    @Operation(summary = "群发公告（全员未读 + WebSocket 广播）")
    @PostMapping
    public Result<AnnouncementView> publish(@AuthenticationPrincipal LoginUser principal,
                                            @Valid @RequestBody AnnouncementRequest request) {
        return Result.ok(announcementService.publish(principal.id(), request));
    }

    @PreAuthorize("hasAuthority('announcement:publish')")
    @Operation(summary = "删除公告")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        announcementService.delete(id);
        return Result.ok();
    }
}
