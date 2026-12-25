package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseDetail;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CourseView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialDetail;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialSummary;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.service.CourseService;
import edu.hebeu.campus.module.library.service.FeedbackService;
import edu.hebeu.campus.module.library.service.MaterialService;
import edu.hebeu.campus.module.library.storage.FileStorageService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "公共-课程资料库")
@RestController
@RequestMapping("/api/v1/public")
public class PublicLibraryController {

    private final CourseService courseService;
    private final MaterialService materialService;
    private final FileStorageService fileStorageService;
    private final FeedbackService feedbackService;

    public PublicLibraryController(CourseService courseService,
                                   MaterialService materialService,
                                   FileStorageService fileStorageService,
                                   FeedbackService feedbackService) {
        this.courseService = courseService;
        this.materialService = materialService;
        this.fileStorageService = fileStorageService;
        this.feedbackService = feedbackService;
    }

    @Operation(summary = "课程搜索（课程名称、教师、开课年份）")
    @GetMapping("/courses")
    public Result<List<CourseView>> courses(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String teacher,
                                            @RequestParam(required = false) Integer year) {
        return Result.ok(courseService.search(keyword, teacher, year, true));
    }

    @Operation(summary = "课程详情与已审核通过的资料列表")
    @GetMapping("/courses/{id}")
    public Result<CourseDetail> courseDetail(@PathVariable Long id,
                                             @RequestParam(defaultValue = "latest") String sort) {
        CourseView course = courseService.view(id);
        if (!CourseService.STATUS_ACTIVE.equals(course.status())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或已下架");
        }
        PageResult<MaterialSummary> page = materialService.search(MaterialService.CATEGORY_COURSE, id, null, sort, 1, 100);
        return Result.ok(new CourseDetail(course, page.records()));
    }

    @Operation(summary = "资料检索（课程资料与资源分享；keyword 检索标题与 Markdown 正文）")
    @GetMapping("/materials")
    public Result<PageResult<MaterialSummary>> materials(@RequestParam(required = false) String category,
                                                         @RequestParam(required = false) Long courseId,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(defaultValue = "latest") String sort,
                                                         @RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "10") long size) {
        return Result.ok(materialService.search(category, courseId, keyword, sort, page, size));
    }

    @Operation(summary = "资料详情（Markdown 正文、附件、已通过评论、评分）")
    @GetMapping("/materials/{id}")
    public Result<MaterialDetail> materialDetail(@PathVariable Long id,
                                                 @AuthenticationPrincipal LoginUser principal) {
        boolean reviewer = principal != null && principal.permissions().contains("material:review");
        return Result.ok(materialService.detail(id, principal == null ? null : principal.id(), reviewer));
    }

    @Operation(summary = "附件下载")
    @GetMapping("/files/{id}/download")
    public ResponseEntity<StreamingResponseBody> download(@PathVariable Long id) {
        FileObject file = materialService.requireFile(id);
        InputStream inputStream = fileStorageService.download(file.getObjectKey());
        String encodedName = URLEncoder.encode(file.getOriginalName(), StandardCharsets.UTF_8).replace("+", "%20");
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (file.getMime() != null && !file.getMime().isBlank()) {
            try {
                mediaType = MediaType.parseMediaType(file.getMime());
            } catch (Exception ignored) {
                // 非法 MIME 时回退为二进制流
            }
        }
        StreamingResponseBody body = out -> {
            try (InputStream in = inputStream) {
                in.transferTo(out);
            }
        };
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName);
        if (file.getSize() != null && file.getSize() > 0) {
            builder.contentLength(file.getSize());
        }
        return builder.body(body);
    }

    @Operation(summary = "图片内联查看（仅限常见位图类型，用于树洞图片展示）")
    @GetMapping("/files/{id}/view")
    public ResponseEntity<StreamingResponseBody> view(@PathVariable Long id) {
        FileObject file = materialService.requireFile(id);
        String mime = file.getMime() == null ? "" : file.getMime().toLowerCase();
        MediaType mediaType = switch (mime) {
            case "image/png" -> MediaType.IMAGE_PNG;
            case "image/jpeg", "image/jpg" -> MediaType.IMAGE_JPEG;
            case "image/gif" -> MediaType.IMAGE_GIF;
            case "image/webp" -> MediaType.parseMediaType("image/webp");
            default -> null;
        };
        if (mediaType == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        InputStream inputStream = fileStorageService.download(file.getObjectKey());
        StreamingResponseBody body = out -> {
            try (InputStream in = inputStream) {
                in.transferTo(out);
            }
        };
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400");
        if (file.getSize() != null && file.getSize() > 0) {
            builder.contentLength(file.getSize());
        }
        return builder.body(body);
    }

    @Operation(summary = "提交反馈/举报（登录用户自动关联账号，游客可留联系方式）")
    @PostMapping("/feedback")
    public Result<FeedbackView> feedback(@Valid @RequestBody FeedbackRequest request,
                                         @AuthenticationPrincipal LoginUser principal) {
        return Result.ok(feedbackService.submit(principal == null ? null : principal.id(), request));
    }
}
