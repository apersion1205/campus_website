package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.AttachmentView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.LikeResult;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialDetail;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialSummary;
import edu.hebeu.campus.module.library.dto.LibraryDtos.MaterialUpdateRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.RatingResult;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialAttachment;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.entity.MaterialCommentLike;
import edu.hebeu.campus.module.library.entity.MaterialLike;
import edu.hebeu.campus.module.library.entity.MaterialRating;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.mapper.MaterialAttachmentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentLikeMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialLikeMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.mapper.MaterialRatingMapper;
import org.springframework.dao.DuplicateKeyException;
import edu.hebeu.campus.module.library.storage.FileStorageService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 资料（课程资料 + 资源分享）：上传与附件、审核状态流转、公开检索、详情、评分。
 */
@Service
public class MaterialService {

    public static final String CATEGORY_COURSE = "COURSE";
    public static final String CATEGORY_RESOURCE = "RESOURCE";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private static final int MAX_FILES = 5;
    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXT = Set.of(
            "md", "markdown", "txt", "pdf", "epub", "mobi", "azw3", "djvu", "fb2", "rtf", "odt",
            "doc", "docx", "ppt", "pptx", "xls", "xlsx",
            "zip", "rar", "7z", "java", "py", "c", "cpp", "h", "js", "ts", "json", "xml", "yml", "yaml",
            "png", "jpg", "jpeg", "gif", "webp");

    private final MaterialMapper materialMapper;
    private final MaterialAttachmentMapper attachmentMapper;
    private final MaterialRatingMapper ratingMapper;
    private final MaterialCommentMapper commentMapper;
    private final FileObjectMapper fileObjectMapper;
    private final SysUserMapper userMapper;
    private final CourseService courseService;
    private final FileStorageService fileStorageService;
    private final ViewCountService viewCountService;
    private final MaterialLikeMapper materialLikeMapper;
    private final MaterialCommentLikeMapper commentLikeMapper;

    public MaterialService(MaterialMapper materialMapper,
                           MaterialAttachmentMapper attachmentMapper,
                           MaterialRatingMapper ratingMapper,
                           MaterialCommentMapper commentMapper,
                           FileObjectMapper fileObjectMapper,
                           SysUserMapper userMapper,
                           CourseService courseService,
                           FileStorageService fileStorageService,
                           ViewCountService viewCountService,
                           MaterialLikeMapper materialLikeMapper,
                           MaterialCommentLikeMapper commentLikeMapper) {
        this.materialMapper = materialMapper;
        this.attachmentMapper = attachmentMapper;
        this.ratingMapper = ratingMapper;
        this.commentMapper = commentMapper;
        this.fileObjectMapper = fileObjectMapper;
        this.userMapper = userMapper;
        this.courseService = courseService;
        this.fileStorageService = fileStorageService;
        this.viewCountService = viewCountService;
        this.materialLikeMapper = materialLikeMapper;
        this.commentLikeMapper = commentLikeMapper;
    }

    // ---------- 上传 / 编辑 / 我的上传 ----------

    @Transactional
    public Material upload(Long userId, String title, String category, Long courseId, String contentMd, List<MultipartFile> files) {
        if (title == null || title.isBlank() || title.trim().length() > 128) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "标题不能为空且不超过 128 字");
        }
        if (contentMd != null && contentMd.length() > 50000) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "正文内容过长（最多 50000 字）");
        }
        if (!CATEGORY_COURSE.equals(category) && !CATEGORY_RESOURCE.equals(category)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "资料分类不合法");
        }
        Long finalCourseId = null;
        if (CATEGORY_COURSE.equals(category)) {
            if (courseId == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "课程资料必须选择所属课程");
            }
            courseService.requireActive(courseId);
            finalCourseId = courseId;
        }
        List<MultipartFile> realFiles = files == null ? List.of() : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (realFiles.size() > MAX_FILES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "单次最多上传 " + MAX_FILES + " 个附件");
        }

        Material material = new Material();
        material.setTitle(title.trim());
        material.setContentMd(contentMd);
        material.setCategory(category);
        material.setCourseId(finalCourseId);
        material.setUploaderId(userId);
        material.setStatus(STATUS_PENDING);
        materialMapper.insert(material);

        int order = 0;
        for (MultipartFile file : realFiles) {
            saveAttachment(material.getId(), userId, file, order++);
        }
        return material;
    }

    @Transactional
    public Material updateOwn(Long userId, Long id, MaterialUpdateRequest request) {
        Material material = requireOwned(userId, id);
        material.setTitle(request.title().trim());
        material.setContentMd(request.contentMd());
        // 修改后重新进入审核队列
        material.setStatus(STATUS_PENDING);
        material.setReviewRemark(null);
        material.setReviewerId(null);
        materialMapper.updateById(material);
        return material;
    }

    public void deleteOwn(Long userId, Long id) {
        requireOwned(userId, id);
        materialMapper.deleteById(id);
    }

    public List<MaterialSummary> mine(Long userId) {
        List<Material> list = materialMapper.selectList(Wrappers.<Material>lambdaQuery()
                .eq(Material::getUploaderId, userId)
                .orderByDesc(Material::getCreatedAt, Material::getId));
        return toSummaries(list);
    }

    // ---------- 公开检索 / 详情 / 评分 ----------

    public PageResult<MaterialSummary> search(String category, Long courseId, String keyword, String sort, long page, long size) {
        Page<Material> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<Material> query = Wrappers.<Material>lambdaQuery().eq(Material::getStatus, STATUS_APPROVED);
        if (category != null && !category.isBlank()) {
            query.eq(Material::getCategory, category);
        }
        if (courseId != null) {
            query.eq(Material::getCourseId, courseId);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            // 优先走 ngram 全文索引，同时保留 LIKE 兜底（短关键词或索引未命中场景）
            query.and(w -> w.apply("MATCH(title, content_md) AGAINST ({0} IN NATURAL LANGUAGE MODE)", kw)
                    .or().like(Material::getTitle, kw)
                    .or().like(Material::getContentMd, kw));
        }
        if ("rating".equals(sort)) {
            query.orderByDesc(Material::getRatingAvg, Material::getRatingCount, Material::getId);
        } else {
            query.orderByDesc(Material::getUpdatedAt, Material::getId);
        }
        IPage<Material> result = materialMapper.selectPage(pageParam, query);
        List<MaterialSummary> summaries = toSummaries(result.getRecords());
        return new PageResult<>(summaries, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public MaterialDetail detail(Long id, Long currentUserId, boolean allowUnpublished) {
        Material material = materialMapper.selectById(id);
        // 审核人员可查看全部状态；上传者本人可查看自己尚未通过审核的资料
        boolean owner = currentUserId != null && currentUserId.equals(material == null ? null : material.getUploaderId());
        if (material == null || (!STATUS_APPROVED.equals(material.getStatus()) && !allowUnpublished && !owner)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在或尚未通过审核");
        }
        // 浏览计数先写 Redis，由 ViewCountService 定时批量回写，避免热点行 UPDATE 争用
        long pendingViews = viewCountService.increment(id);

        List<MaterialAttachment> attachments = attachmentMapper.selectList(Wrappers.<MaterialAttachment>lambdaQuery()
                .eq(MaterialAttachment::getMaterialId, id)
                .orderByAsc(MaterialAttachment::getSortOrder));
        List<AttachmentView> attachmentViews = new ArrayList<>();
        if (!attachments.isEmpty()) {
            Map<Long, FileObject> files = fileObjectMapper.selectBatchIds(
                    attachments.stream().map(MaterialAttachment::getFileId).toList()).stream()
                    .collect(Collectors.toMap(FileObject::getId, f -> f));
            for (MaterialAttachment a : attachments) {
                FileObject f = files.get(a.getFileId());
                if (f != null) {
                    attachmentViews.add(new AttachmentView(f.getId(), f.getOriginalName(), f.getSize(), f.getMime()));
                }
            }
        }

        List<MaterialComment> comments = commentMapper.selectList(Wrappers.<MaterialComment>lambdaQuery()
                .eq(MaterialComment::getMaterialId, id)
                .eq(MaterialComment::getStatus, CommentService.STATUS_APPROVED)
                .orderByAsc(MaterialComment::getCreatedAt, MaterialComment::getId));
        // 收集评论作者与回复目标信息（父评论可能已隐藏，需单独补查）
        Set<Long> userIds = comments.stream().map(MaterialComment::getUserId).collect(Collectors.toSet());
        Set<Long> parentIds = comments.stream().map(MaterialComment::getParentId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, MaterialComment> parents = new HashMap<>();
        if (!parentIds.isEmpty()) {
            commentMapper.selectBatchIds(parentIds).forEach(p -> parents.put(p.getId(), p));
            parents.values().forEach(p -> userIds.add(p.getUserId()));
        }
        Map<Long, SysUser> users = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
        Set<Long> likedCommentIds = currentUserId == null || comments.isEmpty() ? Set.of()
                : commentLikeMapper.selectList(Wrappers.<MaterialCommentLike>lambdaQuery()
                        .eq(MaterialCommentLike::getUserId, currentUserId)
                        .in(MaterialCommentLike::getCommentId, comments.stream().map(MaterialComment::getId).toList()))
                .stream().map(MaterialCommentLike::getCommentId).collect(Collectors.toSet());
        List<CommentView> commentViews = comments.stream().map(c -> {
            SysUser author = users.get(c.getUserId());
            String nickname = author == null || author.getNickname() == null || author.getNickname().isBlank()
                    ? "同学" : author.getNickname();
            String avatarUrl = author == null ? null : author.getAvatarUrl();
            MaterialComment parent = c.getParentId() == null ? null : parents.get(c.getParentId());
            Long replyToUserId = parent == null ? null : parent.getUserId();
            String replyToNickname = null;
            if (parent != null) {
                SysUser replyUser = users.get(parent.getUserId());
                replyToNickname = replyUser == null || replyUser.getNickname() == null || replyUser.getNickname().isBlank()
                        ? "同学" : replyUser.getNickname();
            }
            return new CommentView(c.getId(), c.getUserId(), nickname, avatarUrl, c.getParentId(),
                    replyToUserId, replyToNickname, c.getContent(), c.getStatus(), c.getSensitiveHit(),
                    c.getLikeCount() == null ? 0 : c.getLikeCount(), likedCommentIds.contains(c.getId()),
                    currentUserId != null && currentUserId.equals(c.getUserId()), c.getCreatedAt());
        }).toList();

        Integer myRating = null;
        if (currentUserId != null) {
            MaterialRating rating = ratingMapper.selectOne(Wrappers.<MaterialRating>lambdaQuery()
                    .eq(MaterialRating::getMaterialId, id).eq(MaterialRating::getUserId, currentUserId));
            if (rating != null) {
                myRating = rating.getScore();
            }
        }
        boolean liked = false;
        if (currentUserId != null) {
            Long likeCount = materialLikeMapper.selectCount(Wrappers.<MaterialLike>lambdaQuery()
                    .eq(MaterialLike::getMaterialId, id).eq(MaterialLike::getUserId, currentUserId));
            liked = likeCount != null && likeCount > 0;
        }
        String uploaderNickname = "CRAWLER".equals(material.getOrigin())
                ? "开源资料" : userNicknames(Set.of(material.getUploaderId())).getOrDefault(material.getUploaderId(), "同学");
        String courseName = material.getCourseId() == null ? null : courseService.courseNames(Set.of(material.getCourseId())).get(material.getCourseId());
        return new MaterialDetail(material.getId(), material.getTitle(), material.getContentMd(), material.getCategory(),
                material.getCourseId(), courseName, material.getUploaderId(), uploaderNickname, material.getStatus(),
                material.getRatingAvg(), material.getRatingCount(), material.getCommentCount(),
                (material.getViewCount() == null ? 0 : material.getViewCount()) + (int) Math.max(pendingViews, 0L),
                myRating, attachmentViews, commentViews,
                material.getOrigin() == null ? "USER" : material.getOrigin(),
                material.getSourceUrl(), material.getSourceName(), material.getLicense(),
                material.getCreatedAt(), material.getUpdatedAt(),
                material.getLikeCount() == null ? 0 : material.getLikeCount(), liked);
    }

    @Transactional
    public RatingResult rate(Long userId, Long materialId, int score) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || !STATUS_APPROVED.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在或尚未通过审核");
        }
        if (score < 1 || score > 5) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "评分为 1-5 星");
        }
        MaterialRating existing = ratingMapper.selectOne(Wrappers.<MaterialRating>lambdaQuery()
                .eq(MaterialRating::getMaterialId, materialId).eq(MaterialRating::getUserId, userId));
        if (existing == null) {
            MaterialRating rating = new MaterialRating();
            rating.setMaterialId(materialId);
            rating.setUserId(userId);
            rating.setScore(score);
            ratingMapper.insert(rating);
        } else if (!Objects.equals(existing.getScore(), score)) {
            existing.setScore(score);
            ratingMapper.updateById(existing);
        } else {
            // 评分未变化：无需重复写库，直接返回当前评分信息
            return new RatingResult(score, material.getRatingAvg(), material.getRatingCount());
        }
        List<MaterialRating> all = ratingMapper.selectList(Wrappers.<MaterialRating>lambdaQuery().eq(MaterialRating::getMaterialId, materialId));
        int count = all.size();
        BigDecimal sum = all.stream().map(r -> BigDecimal.valueOf(r.getScore())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal avg = count == 0 ? BigDecimal.ZERO : sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                .eq(Material::getId, materialId)
                .setSql("rating_avg = {0}", avg)
                .setSql("rating_count = {0}", count));
        return new RatingResult(score, avg, count);
    }

    /** 资料点赞/取消点赞（幂等切换），返回点赞状态与总数 */
    @Transactional
    public LikeResult toggleLike(Long userId, Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || !STATUS_APPROVED.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在或尚未通过审核");
        }
        MaterialLike existing = materialLikeMapper.selectOne(Wrappers.<MaterialLike>lambdaQuery()
                .eq(MaterialLike::getMaterialId, materialId)
                .eq(MaterialLike::getUserId, userId));
        boolean liked;
        if (existing != null) {
            materialLikeMapper.deleteById(existing.getId());
            liked = false;
        } else {
            MaterialLike like = new MaterialLike();
            like.setMaterialId(materialId);
            like.setUserId(userId);
            try {
                materialLikeMapper.insert(like);
            } catch (DuplicateKeyException ignored) {
                // 并发重复点赞按已点赞处理
            }
            liked = true;
        }
        Long count = materialLikeMapper.selectCount(Wrappers.<MaterialLike>lambdaQuery().eq(MaterialLike::getMaterialId, materialId));
        long total = count == null ? 0 : count;
        materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                .eq(Material::getId, materialId)
                .setSql("like_count = {0}", total));
        return new LikeResult(liked, total);
    }

    // ---------- 管理端审核 ----------

    public PageResult<MaterialSummary> listForAdmin(String status, String category, String keyword, long page, long size) {
        Page<Material> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<Material> query = Wrappers.<Material>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(Material::getStatus, status);
        }
        if (category != null && !category.isBlank()) {
            query.eq(Material::getCategory, category);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.like(Material::getTitle, keyword.trim());
        }
        query.orderByDesc(Material::getCreatedAt, Material::getId);
        IPage<Material> result = materialMapper.selectPage(pageParam, query);
        return new PageResult<>(toSummaries(result.getRecords()), result.getTotal(), result.getCurrent(), result.getSize());
    }

    public Material approve(Long id, Long reviewerId) {
        Material material = require(id);
        if (STATUS_APPROVED.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "资料已通过审核");
        }
        material.setStatus(STATUS_APPROVED);
        material.setReviewerId(reviewerId);
        materialMapper.updateById(material);
        return material;
    }

    public Material reject(Long id, Long reviewerId, String remark) {
        Material material = require(id);
        if (!STATUS_PENDING.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的资料可以驳回");
        }
        material.setStatus(STATUS_REJECTED);
        material.setReviewRemark(remark);
        material.setReviewerId(reviewerId);
        materialMapper.updateById(material);
        return material;
    }

    public Material hide(Long id, Long reviewerId) {
        Material material = require(id);
        material.setStatus(STATUS_HIDDEN);
        material.setReviewerId(reviewerId);
        materialMapper.updateById(material);
        return material;
    }

    public Material restore(Long id, Long reviewerId) {
        Material material = require(id);
        if (!STATUS_HIDDEN.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅已隐藏的资料可以恢复");
        }
        material.setStatus(STATUS_APPROVED);
        material.setReviewerId(reviewerId);
        materialMapper.updateById(material);
        return material;
    }

    public FileObject requireFile(Long fileId) {
        FileObject file = fileObjectMapper.selectById(fileId);
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        return file;
    }

    // ---------- 私有辅助 ----------

    private void saveAttachment(Long materialId, Long uploaderId, MultipartFile file, int order) {
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "单个附件不能超过 20MB");
        }
        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        original = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        if (original.isBlank()) {
            original = "file";
        }
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) {
            ext = original.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的附件类型: " + (ext.isEmpty() ? original : ext));
        }
        try {
            byte[] bytes = file.getBytes();
            String objectKey = "library/" + LocalDate.now() + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
            fileStorageService.upload(objectKey, new ByteArrayInputStream(bytes), bytes.length, file.getContentType());
            FileObject fileObject = new FileObject();
            fileObject.setObjectKey(objectKey);
            fileObject.setOriginalName(original);
            fileObject.setSize((long) bytes.length);
            fileObject.setMime(file.getContentType());
            fileObject.setSha256(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
            fileObject.setUploaderId(uploaderId);
            fileObjectMapper.insert(fileObject);

            MaterialAttachment attachment = new MaterialAttachment();
            attachment.setMaterialId(materialId);
            attachment.setFileId(fileObject.getId());
            attachment.setSortOrder(order);
            attachmentMapper.insert(attachment);
        } catch (IOException | java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("保存附件失败", ex);
        }
    }

    private List<MaterialSummary> toSummaries(List<Material> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> courseIds = list.stream().map(Material::getCourseId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> courseNames = courseService.courseNames(courseIds);
        Map<Long, String> nicknames = userNicknames(list.stream().map(Material::getUploaderId).collect(Collectors.toSet()));
        Map<Long, Long> attachmentCounts = attachmentMapper.selectList(Wrappers.<MaterialAttachment>lambdaQuery()
                        .in(MaterialAttachment::getMaterialId, list.stream().map(Material::getId).toList()))
                .stream().collect(Collectors.groupingBy(MaterialAttachment::getMaterialId, Collectors.counting()));
        return list.stream().map(m -> new MaterialSummary(m.getId(), m.getTitle(), m.getCategory(), m.getCourseId(),
                m.getCourseId() == null ? null : courseNames.get(m.getCourseId()), m.getUploaderId(),
                "CRAWLER".equals(m.getOrigin()) ? "开源资料"
                        : nicknames.getOrDefault(m.getUploaderId(), "同学"),
                m.getStatus(), m.getReviewRemark(), m.getRatingAvg(),
                m.getRatingCount(), m.getCommentCount(), attachmentCounts.getOrDefault(m.getId(), 0L).intValue(),
                m.getViewCount(), m.getOrigin() == null ? "USER" : m.getOrigin(),
                m.getSourceUrl(), m.getSourceName(), m.getLicense(),
                m.getCreatedAt(), m.getUpdatedAt(), m.getLikeCount() == null ? 0 : m.getLikeCount())).toList();
    }

    private Map<Long, String> userNicknames(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u.getNickname() == null || u.getNickname().isBlank() ? "同学" : u.getNickname(), (a, b) -> a));
    }

    private Material require(Long id) {
        Material material = materialMapper.selectById(id);
        if (material == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在");
        }
        return material;
    }

    private Material requireOwned(Long userId, Long id) {
        Material material = require(id);
        if (!material.getUploaderId().equals(userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在或无权操作");
        }
        return material;
    }
}
