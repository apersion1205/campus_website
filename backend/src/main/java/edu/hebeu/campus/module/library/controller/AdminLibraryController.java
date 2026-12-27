package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackHandleRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialSummary;
import edu.hebeu.campus.module.library.dto.LibraryDtos.ReviewRemarkRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.SensitiveWordRequest;
import edu.hebeu.campus.module.library.entity.Course;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.SensitiveWord;
import edu.hebeu.campus.module.library.service.CommentService;
import edu.hebeu.campus.module.library.service.CourseService;
import edu.hebeu.campus.module.library.service.FeedbackService;
import edu.hebeu.campus.module.library.service.MaterialService;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "管理-课程资料库")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminLibraryController {

    private final CourseService courseService;
    private final MaterialService materialService;
    private final CommentService commentService;
    private final SensitiveWordService sensitiveWordService;
    private final FeedbackService feedbackService;

    public AdminLibraryController(CourseService courseService,
                                  MaterialService materialService,
                                  CommentService commentService,
                                  SensitiveWordService sensitiveWordService,
                                  FeedbackService feedbackService) {
        this.courseService = courseService;
        this.materialService = materialService;
        this.commentService = commentService;
        this.sensitiveWordService = sensitiveWordService;
        this.feedbackService = feedbackService;
    }

    // ---------- 课程管理 ----------

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "全部课程（含已隐藏）")
    @GetMapping("/courses")
    public Result<List<CourseView>> courses() {
        return Result.ok(courseService.search(null, null, null, false));
    }

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "新增课程")
    @PostMapping("/courses")
    public Result<Course> createCourse(@Valid @RequestBody CourseRequest request, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(courseService.create(request, principal.id()));
    }

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "修改课程")
    @PutMapping("/courses/{id}")
    public Result<Course> updateCourse(@PathVariable Long id, @Valid @RequestBody CourseRequest request) {
        return Result.ok(courseService.update(id, request));
    }

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "删除课程")
    @DeleteMapping("/courses/{id}")
    public Result<Void> deleteCourse(@PathVariable Long id) {
        courseService.delete(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "上传课程教材照（multipart：image，name 可选）")
    @PostMapping(value = "/courses/{id}/textbook-images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<CourseView> uploadTextbookImage(@PathVariable Long id,
                                                  @RequestParam("image") MultipartFile image,
                                                  @RequestParam(required = false) String name,
                                                  @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(courseService.addTextbookImage(id, image, name, principal.id()));
    }

    @PreAuthorize("hasAuthority('course:manage')")
    @Operation(summary = "删除课程教材照")
    @DeleteMapping("/courses/{id}/textbook-images/{fileId}")
    public Result<CourseView> deleteTextbookImage(@PathVariable Long id, @PathVariable Long fileId) {
        return Result.ok(courseService.removeTextbookImage(id, fileId));
    }

    // ---------- 资料审核 ----------

    @PreAuthorize("hasAuthority('material:review')")
    @Operation(summary = "资料列表（可按状态/分类/标题筛选）")
    @GetMapping("/materials")
    public Result<PageResult<MaterialSummary>> materials(@RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String category,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "10") long size) {
        return Result.ok(materialService.listForAdmin(status, category, keyword, page, size));
    }

    @PreAuthorize("hasAuthority('material:review')")
    @Operation(summary = "审核通过资料")
    @PostMapping("/materials/{id}/approve")
    public Result<Material> approve(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(materialService.approve(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('material:review')")
    @Operation(summary = "驳回资料（可填原因）")
    @PostMapping("/materials/{id}/reject")
    public Result<Material> reject(@PathVariable Long id,
                                   @RequestBody(required = false) @Valid ReviewRemarkRequest request,
                                   @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(materialService.reject(id, principal.id(), request == null ? null : request.remark()));
    }

    @PreAuthorize("hasAuthority('material:review')")
    @Operation(summary = "下架资料")
    @PostMapping("/materials/{id}/hide")
    public Result<Material> hide(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(materialService.hide(id, principal.id()));
    }

    @PreAuthorize("hasAuthority('material:review')")
    @Operation(summary = "恢复已下架资料")
    @PostMapping("/materials/{id}/restore")
    public Result<Material> restore(@PathVariable Long id, @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(materialService.restore(id, principal.id()));
    }

    // ---------- 评论审核 ----------

    @PreAuthorize("hasAuthority('comment:review')")
    @Operation(summary = "评论列表（按状态筛选，命中敏感词的排在前面）")
    @GetMapping("/comments")
    public Result<List<CommentView>> comments(@RequestParam(required = false) String status) {
        return Result.ok(commentService.listForAdmin(status));
    }

    @PreAuthorize("hasAuthority('comment:review')")
    @Operation(summary = "评论审核通过")
    @PostMapping("/comments/{id}/approve")
    public Result<Void> approveComment(@PathVariable Long id) {
        commentService.approve(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('comment:review')")
    @Operation(summary = "评论驳回")
    @PostMapping("/comments/{id}/reject")
    public Result<Void> rejectComment(@PathVariable Long id) {
        commentService.reject(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('comment:review')")
    @Operation(summary = "评论隐藏/删除")
    @PostMapping("/comments/{id}/hide")
    public Result<Void> hideComment(@PathVariable Long id) {
        commentService.hide(id);
        return Result.ok();
    }

    // ---------- 敏感词 ----------

    @PreAuthorize("hasAuthority('sensitive-word:manage')")
    @Operation(summary = "敏感词列表")
    @GetMapping("/sensitive-words")
    public Result<List<SensitiveWord>> sensitiveWords() {
        return Result.ok(sensitiveWordService.list());
    }

    @PreAuthorize("hasAuthority('sensitive-word:manage')")
    @Operation(summary = "新增敏感词")
    @PostMapping("/sensitive-words")
    public Result<SensitiveWord> addSensitiveWord(@Valid @RequestBody SensitiveWordRequest request) {
        return Result.ok(sensitiveWordService.create(request));
    }

    @PreAuthorize("hasAuthority('sensitive-word:manage')")
    @Operation(summary = "删除敏感词")
    @DeleteMapping("/sensitive-words/{id}")
    public Result<Void> deleteSensitiveWord(@PathVariable Long id) {
        sensitiveWordService.delete(id);
        return Result.ok();
    }

    // ---------- 反馈处理 ----------

    @PreAuthorize("hasAuthority('feedback:handle')")
    @Operation(summary = "反馈列表（可按状态、类型筛选）")
    @GetMapping("/feedback")
    public Result<List<FeedbackView>> feedback(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String type) {
        return Result.ok(feedbackService.list(status, type));
    }

    @PreAuthorize("hasAuthority('feedback:handle')")
    @Operation(summary = "处理反馈/举报")
    @PostMapping("/feedback/{id}/handle")
    public Result<FeedbackView> handleFeedback(@PathVariable Long id,
                                               @Valid @RequestBody FeedbackHandleRequest request,
                                               @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(feedbackService.handle(id, principal.id(), request));
    }
}
