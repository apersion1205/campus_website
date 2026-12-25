package edu.hebeu.campus.module.community.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHolePostView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentRequest;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleDetailView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleLikeResult;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HolePostView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.MuteRequest;
import edu.hebeu.campus.module.community.dto.CommunityDtos.MuteResult;
import edu.hebeu.campus.module.community.service.HoleService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "树洞社区")
@RestController
@RequestMapping("/api/v1")
public class CommunityController {

    private final HoleService holeService;

    public CommunityController(HoleService holeService) {
        this.holeService = holeService;
    }

    // ---------- 公开浏览 ----------

    @Operation(summary = "树洞帖子列表（公开，sort=latest|hot）")
    @GetMapping("/public/holes")
    public Result<PageResult<HolePostView>> publicPosts(@AuthenticationPrincipal LoginUser principal,
                                                        @RequestParam(defaultValue = "latest") String sort,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size) {
        return Result.ok(holeService.listPublic(principal == null ? null : principal.id(), sort, page, size));
    }

    @Operation(summary = "树洞帖子详情与已发布评论（公开）")
    @GetMapping("/public/holes/{id}")
    public Result<HoleDetailView> publicDetail(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        return Result.ok(holeService.detailPublic(id, principal == null ? null : principal.id()));
    }

    // ---------- 用户 ----------

    @Operation(summary = "发布树洞（multipart：content、images；命中敏感词进入待审核）")
    @PostMapping(value = "/holes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<HolePostView> create(@AuthenticationPrincipal LoginUser principal,
                                       @RequestParam String content,
                                       @RequestParam(value = "images", required = false) List<MultipartFile> images) {
        return Result.ok(holeService.createPost(principal.id(), content, images));
    }

    @Operation(summary = "删除本人树洞")
    @DeleteMapping("/holes/{id}")
    public Result<Void> deletePost(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        holeService.deleteOwnPost(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "点赞 / 取消点赞（幂等切换）")
    @PostMapping("/holes/{id}/like")
    public Result<HoleLikeResult> like(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        return Result.ok(holeService.toggleLike(principal.id(), id));
    }

    @Operation(summary = "发表评论或回复评论（命中敏感词进入待审核）")
    @PostMapping("/holes/{id}/comments")
    public Result<HoleCommentView> comment(@AuthenticationPrincipal LoginUser principal,
                                           @PathVariable Long id,
                                           @Valid @RequestBody HoleCommentRequest request) {
        return Result.ok(holeService.addComment(principal.id(), id, request));
    }

    @Operation(summary = "删除本人评论")
    @DeleteMapping("/holes/comments/{id}")
    public Result<Void> deleteComment(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        holeService.deleteOwnComment(principal.id(), id);
        return Result.ok();
    }

    // ---------- 管理端：树洞管理 ----------

    @PreAuthorize("hasAuthority('hole:moderate')")
    @Operation(summary = "后台树洞列表（含真实作者，可按状态/关键词/敏感词筛选）")
    @GetMapping("/admin/holes")
    public Result<PageResult<AdminHolePostView>> adminList(@RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false) Boolean sensitiveOnly,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "10") long size) {
        return Result.ok(holeService.adminList(status, keyword, sensitiveOnly, page, size));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/{id}/approve")
    public Result<AdminHolePostView> adminApprove(@PathVariable Long id) {
        return Result.ok(holeService.adminApprovePost(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/{id}/hide")
    public Result<AdminHolePostView> adminHide(@PathVariable Long id) {
        return Result.ok(holeService.adminHidePost(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/{id}/restore")
    public Result<AdminHolePostView> adminRestore(@PathVariable Long id) {
        return Result.ok(holeService.adminRestorePost(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @DeleteMapping("/admin/holes/{id}")
    public Result<Void> adminDelete(@PathVariable Long id) {
        holeService.adminDeletePost(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @Operation(summary = "后台查看某帖子的全部评论（含待审核/已隐藏与真实作者）")
    @GetMapping("/admin/holes/{id}/comments")
    public Result<List<AdminHoleCommentView>> adminComments(@PathVariable Long id) {
        return Result.ok(holeService.adminComments(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/comments/{id}/approve")
    public Result<AdminHoleCommentView> adminApproveComment(@PathVariable Long id) {
        return Result.ok(holeService.adminApproveComment(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/comments/{id}/hide")
    public Result<AdminHoleCommentView> adminHideComment(@PathVariable Long id) {
        return Result.ok(holeService.adminHideComment(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @PostMapping("/admin/holes/comments/{id}/restore")
    public Result<AdminHoleCommentView> adminRestoreComment(@PathVariable Long id) {
        return Result.ok(holeService.adminRestoreComment(id));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @DeleteMapping("/admin/holes/comments/{id}")
    public Result<Void> adminDeleteComment(@PathVariable Long id) {
        holeService.adminDeleteComment(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @Operation(summary = "禁言用户（分钟）")
    @PostMapping("/admin/users/{userId}/mute")
    public Result<MuteResult> mute(@PathVariable Long userId, @Valid @RequestBody MuteRequest request) {
        return Result.ok(holeService.muteUser(userId, request.minutes()));
    }

    @PreAuthorize("hasAuthority('hole:moderate')")
    @Operation(summary = "解除禁言")
    @DeleteMapping("/admin/users/{userId}/mute")
    public Result<Void> unmute(@PathVariable Long userId) {
        holeService.unmuteUser(userId);
        return Result.ok();
    }
}
