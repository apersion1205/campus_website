package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialSummary;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialUpdateRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.RatingRequest;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.service.CommentService;
import edu.hebeu.campus.module.library.service.FeedbackService;
import edu.hebeu.campus.module.library.service.MaterialService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "课程资料库（用户）")
@RestController
@RequestMapping("/api/v1")
public class MaterialController {

    private final MaterialService materialService;
    private final CommentService commentService;
    private final FeedbackService feedbackService;

    public MaterialController(MaterialService materialService, CommentService commentService, FeedbackService feedbackService) {
        this.materialService = materialService;
        this.commentService = commentService;
        this.feedbackService = feedbackService;
    }

    @Operation(summary = "上传资料（multipart：title、category、courseId、contentMd、files）", description = "category=COURSE 时必须传 courseId；RESOURCE 不关联课程。上传后进入待审核。")
    @PostMapping(value = "/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<Material> upload(@AuthenticationPrincipal LoginUser principal,
                                   @RequestParam String title,
                                   @RequestParam String category,
                                   @RequestParam(required = false) Long courseId,
                                   @RequestParam(required = false) String contentMd,
                                   @RequestParam(value = "files", required = false) List<MultipartFile> files) {
        return Result.ok(materialService.upload(principal.id(), title, category, courseId, contentMd, files));
    }

    @Operation(summary = "我的上传列表")
    @GetMapping("/materials/mine")
    public Result<List<MaterialSummary>> mine(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(materialService.mine(principal.id()));
    }

    @Operation(summary = "编辑本人资料（修改后重新进入待审核）")
    @PutMapping("/materials/{id}")
    public Result<Material> update(@AuthenticationPrincipal LoginUser principal,
                                   @PathVariable Long id,
                                   @Valid @RequestBody MaterialUpdateRequest request) {
        return Result.ok(materialService.updateOwn(principal.id(), id, request));
    }

    @Operation(summary = "删除本人资料")
    @DeleteMapping("/materials/{id}")
    public Result<Void> delete(@AuthenticationPrincipal LoginUser principal, @PathVariable Long id) {
        materialService.deleteOwn(principal.id(), id);
        return Result.ok();
    }

    @Operation(summary = "资料评分（1-5 星，可反复修改，返回最新评分与均分）")
    @PostMapping("/materials/{id}/rating")
    public Result<edu.hebeu.campus.module.library.dto.LibraryDtos.RatingResult> rate(
            @AuthenticationPrincipal LoginUser principal,
            @PathVariable Long id,
            @Valid @RequestBody RatingRequest request) {
        return Result.ok(materialService.rate(principal.id(), id, request.score()));
    }

    @Operation(summary = "资料点赞 / 取消点赞（幂等切换）")
    @PostMapping("/materials/{id}/like")
    public Result<edu.hebeu.campus.module.library.dto.LibraryDtos.LikeResult> likeMaterial(
            @AuthenticationPrincipal LoginUser principal,
            @PathVariable Long id) {
        return Result.ok(materialService.toggleLike(principal.id(), id));
    }

    @Operation(summary = "发表评论或回复评论（未命中敏感词直接展示，命中敏感词进入待审核）")
    @PostMapping("/materials/{id}/comments")
    public Result<edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView> comment(
            @AuthenticationPrincipal LoginUser principal,
            @PathVariable Long id,
            @Valid @RequestBody CommentRequest request) {
        return Result.ok(commentService.addView(principal.id(), id, request.content(), request.parentId()));
    }

    @Operation(summary = "评论点赞 / 取消点赞（幂等切换）")
    @PostMapping("/materials/comments/{commentId}/like")
    public Result<edu.hebeu.campus.module.library.dto.LibraryDtos.LikeResult> likeComment(
            @AuthenticationPrincipal LoginUser principal,
            @PathVariable Long commentId) {
        return Result.ok(commentService.toggleLike(principal.id(), commentId));
    }

    @Operation(summary = "删除本人发表的评论")
    @DeleteMapping("/materials/comments/{commentId}")
    public Result<Void> deleteComment(@AuthenticationPrincipal LoginUser principal, @PathVariable Long commentId) {
        commentService.deleteOwn(principal.id(), commentId);
        return Result.ok();
    }

    @Operation(summary = "我的反馈列表")
    @GetMapping("/feedback/mine")
    public Result<List<FeedbackView>> myFeedback(@AuthenticationPrincipal LoginUser principal) {
        return Result.ok(feedbackService.mine(principal.id()));
    }
}
