package edu.hebeu.campus.module.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.infra.RateLimitService;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.AdminHolePostView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentRequest;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleCommentView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleDetailView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HoleLikeResult;
import edu.hebeu.campus.module.community.dto.CommunityDtos.HolePostView;
import edu.hebeu.campus.module.community.dto.CommunityDtos.MuteResult;
import edu.hebeu.campus.module.community.entity.HoleComment;
import edu.hebeu.campus.module.community.entity.HoleLike;
import edu.hebeu.campus.module.community.entity.HolePost;
import edu.hebeu.campus.module.community.mapper.HoleCommentMapper;
import edu.hebeu.campus.module.community.mapper.HoleLikeMapper;
import edu.hebeu.campus.module.community.mapper.HolePostMapper;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.library.storage.StoredFileService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 树洞社区：匿名发帖（前台匿名、后台可追溯）、评论与回复、点赞、频率限制、敏感词自动待审、后台管理与禁言。
 */
@Service
public class HoleService {

    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_HIDDEN = "HIDDEN";

    public static final int MAX_IMAGES = 9;
    public static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    public static final int MAX_POST_LENGTH = 5000;
    public static final int MAX_COMMENT_LENGTH = 1000;
    private static final Duration POST_COOLDOWN = Duration.ofSeconds(60);
    private static final Duration COMMENT_COOLDOWN = Duration.ofSeconds(10);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final HolePostMapper postMapper;
    private final HoleCommentMapper commentMapper;
    private final HoleLikeMapper likeMapper;
    private final SysUserMapper userMapper;
    private final SensitiveWordService sensitiveWordService;
    private final RateLimitService rateLimitService;
    private final StoredFileService storedFileService;
    private final ObjectMapper objectMapper;

    public HoleService(HolePostMapper postMapper,
                       HoleCommentMapper commentMapper,
                       HoleLikeMapper likeMapper,
                       SysUserMapper userMapper,
                       SensitiveWordService sensitiveWordService,
                       RateLimitService rateLimitService,
                       StoredFileService storedFileService,
                       ObjectMapper objectMapper) {
        this.postMapper = postMapper;
        this.commentMapper = commentMapper;
        this.likeMapper = likeMapper;
        this.userMapper = userMapper;
        this.sensitiveWordService = sensitiveWordService;
        this.rateLimitService = rateLimitService;
        this.storedFileService = storedFileService;
        this.objectMapper = objectMapper;
    }

    // ---------- 发帖 ----------

    @Transactional
    public HolePostView createPost(Long userId, String content, List<MultipartFile> images) {
        checkNotMuted(userId);
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "帖子内容不能为空");
        }
        if (text.length() > MAX_POST_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "帖子内容不超过 " + MAX_POST_LENGTH + " 字");
        }
        List<MultipartFile> realImages = images == null ? List.of()
                : images.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (realImages.size() > MAX_IMAGES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "最多上传 " + MAX_IMAGES + " 张图片");
        }
        if (!rateLimitService.tryAcquire("hole:post:" + userId, POST_COOLDOWN)) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "发帖过于频繁，请 1 分钟后再试");
        }
        boolean sensitive = sensitiveWordService.contains(text);
        HolePost post = new HolePost();
        post.setAuthorId(userId);
        post.setAnonAlias(newAlias());
        post.setContent(text);
        post.setLikeCount(0);
        post.setCommentCount(0);
        post.setStatus(sensitive ? STATUS_PENDING : STATUS_PUBLISHED);
        post.setSensitiveHit(sensitive ? 1 : 0);
        postMapper.insert(post);

        if (!realImages.isEmpty()) {
            List<ImageRef> refs = new ArrayList<>();
            for (MultipartFile image : realImages) {
                FileObject stored = storedFileService.store(image, userId, "hole",
                        StoredFileService.IMAGE_EXT, MAX_IMAGE_SIZE);
                refs.add(new ImageRef(stored.getId(), imageUrl(stored.getId())));
            }
            try {
                post.setImages(objectMapper.writeValueAsString(refs));
            } catch (Exception ex) {
                throw new IllegalStateException("序列化图片列表失败", ex);
            }
            postMapper.updateById(post);
        }
        return toPostView(post, userId);
    }

    // ---------- 公开浏览 ----------

    public PageResult<HolePostView> listPublic(Long currentUserId, String sort, long page, long size) {
        Page<HolePost> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<HolePost> query = Wrappers.<HolePost>lambdaQuery()
                .eq(HolePost::getStatus, STATUS_PUBLISHED);
        if ("hot".equals(sort)) {
            query.orderByDesc(HolePost::getLikeCount, HolePost::getCommentCount, HolePost::getId);
        } else {
            query.orderByDesc(HolePost::getCreatedAt, HolePost::getId);
        }
        IPage<HolePost> result = postMapper.selectPage(pageParam, query);
        return new PageResult<>(toPostViews(result.getRecords(), currentUserId), result.getTotal(),
                result.getCurrent(), result.getSize());
    }

    public HoleDetailView detailPublic(Long postId, Long currentUserId) {
        HolePost post = requirePublishedPost(postId);
        List<HoleComment> comments = commentMapper.selectList(Wrappers.<HoleComment>lambdaQuery()
                .eq(HoleComment::getPostId, postId)
                .eq(HoleComment::getStatus, STATUS_PUBLISHED)
                .orderByAsc(HoleComment::getCreatedAt, HoleComment::getId));
        Map<Long, String> aliasById = comments.stream()
                .collect(Collectors.toMap(HoleComment::getId, HoleComment::getAnonAlias, (a, b) -> a));
        List<HoleCommentView> views = comments.stream()
                .map(c -> new HoleCommentView(c.getId(), c.getPostId(), c.getAnonAlias(), c.getContent(),
                        c.getParentId(), c.getParentId() == null ? null : aliasById.get(c.getParentId()),
                        c.getStatus(), Objects.equals(c.getAuthorId(), currentUserId), c.getCreatedAt()))
                .toList();
        return new HoleDetailView(toPostView(post, currentUserId), views);
    }

    // ---------- 点赞 / 评论 / 删除 ----------

    @Transactional
    public HoleLikeResult toggleLike(Long userId, Long postId) {
        HolePost post = requirePublishedPost(postId);
        HoleLike existing = likeMapper.selectOne(Wrappers.<HoleLike>lambdaQuery()
                .eq(HoleLike::getPostId, postId)
                .eq(HoleLike::getUserId, userId));
        boolean liked;
        if (existing != null) {
            likeMapper.deleteById(existing.getId());
            liked = false;
        } else {
            HoleLike like = new HoleLike();
            like.setPostId(postId);
            like.setUserId(userId);
            try {
                likeMapper.insert(like);
            } catch (DuplicateKeyException ignored) {
                // 并发重复点赞按已点赞处理
            }
            liked = true;
        }
        int count = recountLikes(postId);
        return new HoleLikeResult(liked, count);
    }

    @Transactional
    public HoleCommentView addComment(Long userId, Long postId, HoleCommentRequest request) {
        checkNotMuted(userId);
        requirePublishedPost(postId);
        String text = request.content() == null ? "" : request.content().trim();
        if (text.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "评论内容不能为空");
        }
        if (text.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "评论不超过 " + MAX_COMMENT_LENGTH + " 字");
        }
        String replyToAlias = null;
        if (request.parentId() != null) {
            HoleComment parent = commentMapper.selectById(request.parentId());
            if (parent == null || !Objects.equals(parent.getPostId(), postId)
                    || !STATUS_PUBLISHED.equals(parent.getStatus())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "回复的评论不存在");
            }
            replyToAlias = parent.getAnonAlias();
        }
        if (!rateLimitService.tryAcquire("hole:comment:" + userId, COMMENT_COOLDOWN)) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "评论太频繁，请 10 秒后再试");
        }
        boolean sensitive = sensitiveWordService.contains(text);
        HoleComment comment = new HoleComment();
        comment.setPostId(postId);
        comment.setAuthorId(userId);
        comment.setAnonAlias(newAlias());
        comment.setContent(text);
        comment.setParentId(request.parentId());
        comment.setStatus(sensitive ? STATUS_PENDING : STATUS_PUBLISHED);
        comment.setSensitiveHit(sensitive ? 1 : 0);
        commentMapper.insert(comment);
        if (STATUS_PUBLISHED.equals(comment.getStatus())) {
            syncCommentCount(postId);
        }
        return new HoleCommentView(comment.getId(), postId, comment.getAnonAlias(), text, comment.getParentId(),
                replyToAlias, comment.getStatus(), true, comment.getCreatedAt());
    }

    public void deleteOwnPost(Long userId, Long postId) {
        HolePost post = requirePost(postId);
        if (!Objects.equals(post.getAuthorId(), userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能删除自己发布的内容");
        }
        postMapper.deleteById(postId);
    }

    @Transactional
    public void deleteOwnComment(Long userId, Long commentId) {
        HoleComment comment = requireComment(commentId);
        if (!Objects.equals(comment.getAuthorId(), userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能删除自己发布的内容");
        }
        commentMapper.deleteById(commentId);
        if (STATUS_PUBLISHED.equals(comment.getStatus())) {
            syncCommentCount(comment.getPostId());
        }
    }

    // ---------- 管理端：帖子 ----------

    public PageResult<AdminHolePostView> adminList(String status, String keyword, Boolean sensitiveOnly,
                                                   long page, long size) {
        Page<HolePost> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<HolePost> query = Wrappers.<HolePost>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(HolePost::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.like(HolePost::getContent, keyword.trim());
        }
        if (Boolean.TRUE.equals(sensitiveOnly)) {
            query.eq(HolePost::getSensitiveHit, 1);
        }
        query.orderByDesc(HolePost::getCreatedAt, HolePost::getId);
        IPage<HolePost> result = postMapper.selectPage(pageParam, query);
        List<HolePost> records = result.getRecords();
        Map<Long, SysUser> authors = authors(records.stream().map(HolePost::getAuthorId).collect(Collectors.toSet()));
        List<AdminHolePostView> views = records.stream().map(p -> {
            SysUser author = authors.get(p.getAuthorId());
            return new AdminHolePostView(p.getId(), p.getAuthorId(), nickname(author), studentNo(author),
                    p.getAnonAlias(), p.getContent(), parseImageUrls(p.getImages()), value(p.getLikeCount()),
                    value(p.getCommentCount()), p.getStatus(), value(p.getSensitiveHit()) == 1, p.getCreatedAt());
        }).toList();
        return new PageResult<>(views, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public AdminHolePostView adminApprovePost(Long postId) {
        HolePost post = requirePost(postId);
        if (!STATUS_PENDING.equals(post.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的树洞可以发布");
        }
        updatePostStatus(post, STATUS_PUBLISHED);
        return adminView(post);
    }

    public AdminHolePostView adminHidePost(Long postId) {
        HolePost post = requirePost(postId);
        if (STATUS_HIDDEN.equals(post.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "树洞已隐藏");
        }
        updatePostStatus(post, STATUS_HIDDEN);
        return adminView(post);
    }

    public AdminHolePostView adminRestorePost(Long postId) {
        HolePost post = requirePost(postId);
        if (!STATUS_HIDDEN.equals(post.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅已隐藏的树洞可以恢复");
        }
        updatePostStatus(post, STATUS_PUBLISHED);
        return adminView(post);
    }

    public void adminDeletePost(Long postId) {
        requirePost(postId);
        postMapper.deleteById(postId);
    }

    // ---------- 管理端：评论 ----------

    public List<AdminHoleCommentView> adminComments(Long postId) {
        requirePost(postId);
        List<HoleComment> comments = commentMapper.selectList(Wrappers.<HoleComment>lambdaQuery()
                .eq(HoleComment::getPostId, postId)
                .orderByAsc(HoleComment::getCreatedAt, HoleComment::getId));
        Map<Long, SysUser> authors = authors(comments.stream().map(HoleComment::getAuthorId).collect(Collectors.toSet()));
        return comments.stream().map(c -> {
            SysUser author = authors.get(c.getAuthorId());
            return new AdminHoleCommentView(c.getId(), c.getPostId(), c.getAuthorId(), nickname(author),
                    studentNo(author), c.getAnonAlias(), c.getContent(), c.getParentId(), c.getStatus(),
                    value(c.getSensitiveHit()) == 1, c.getCreatedAt());
        }).toList();
    }

    public AdminHoleCommentView adminApproveComment(Long commentId) {
        HoleComment comment = requireComment(commentId);
        if (!STATUS_PENDING.equals(comment.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的评论可以发布");
        }
        comment.setStatus(STATUS_PUBLISHED);
        commentMapper.updateById(comment);
        syncCommentCount(comment.getPostId());
        return adminCommentView(comment);
    }

    public AdminHoleCommentView adminHideComment(Long commentId) {
        HoleComment comment = requireComment(commentId);
        comment.setStatus(STATUS_HIDDEN);
        commentMapper.updateById(comment);
        syncCommentCount(comment.getPostId());
        return adminCommentView(comment);
    }

    public AdminHoleCommentView adminRestoreComment(Long commentId) {
        HoleComment comment = requireComment(commentId);
        comment.setStatus(STATUS_PUBLISHED);
        commentMapper.updateById(comment);
        syncCommentCount(comment.getPostId());
        return adminCommentView(comment);
    }

    @Transactional
    public void adminDeleteComment(Long commentId) {
        HoleComment comment = requireComment(commentId);
        commentMapper.deleteById(commentId);
        syncCommentCount(comment.getPostId());
    }

    // ---------- 管理端：禁言 ----------

    public MuteResult muteUser(Long userId, int minutes) {
        requireUser(userId);
        LocalDateTime until = LocalDateTime.now().plusMinutes(minutes);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .setSql("muted_until = {0}", until));
        return new MuteResult(userId, until);
    }

    public void unmuteUser(Long userId) {
        requireUser(userId);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .setSql("muted_until = NULL"));
    }

    // ---------- 私有辅助 ----------

    private void checkNotMuted(Long userId) {
        SysUser user = requireUser(userId);
        if (user.getMutedUntil() != null && user.getMutedUntil().isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "您已被禁言至 " + TIME_FORMAT.format(user.getMutedUntil()) + "，暂时无法发言");
        }
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private HolePost requirePost(Long postId) {
        HolePost post = postMapper.selectById(postId);
        if (post == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "树洞内容不存在");
        }
        return post;
    }

    private HolePost requirePublishedPost(Long postId) {
        HolePost post = postMapper.selectById(postId);
        if (post == null || !STATUS_PUBLISHED.equals(post.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "内容不存在或已下架");
        }
        return post;
    }

    private HoleComment requireComment(Long commentId) {
        HoleComment comment = commentMapper.selectById(commentId);
        if (comment == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "评论不存在");
        }
        return comment;
    }

    private void updatePostStatus(HolePost post, String status) {
        post.setStatus(status);
        postMapper.updateById(post);
    }

    private int recountLikes(Long postId) {
        Long count = likeMapper.selectCount(Wrappers.<HoleLike>lambdaQuery().eq(HoleLike::getPostId, postId));
        int value = count == null ? 0 : count.intValue();
        postMapper.update(null, Wrappers.<HolePost>lambdaUpdate()
                .eq(HolePost::getId, postId)
                .setSql("like_count = {0}", value));
        return value;
    }

    private void syncCommentCount(Long postId) {
        Long count = commentMapper.selectCount(Wrappers.<HoleComment>lambdaQuery()
                .eq(HoleComment::getPostId, postId)
                .eq(HoleComment::getStatus, STATUS_PUBLISHED));
        postMapper.update(null, Wrappers.<HolePost>lambdaUpdate()
                .eq(HolePost::getId, postId)
                .setSql("comment_count = {0}", count == null ? 0 : count.intValue()));
    }

    private HolePostView toPostView(HolePost post, Long currentUserId) {
        return toPostViews(List.of(post), currentUserId).get(0);
    }

    private List<HolePostView> toPostViews(List<HolePost> posts, Long currentUserId) {
        if (posts.isEmpty()) {
            return List.of();
        }
        Set<Long> likedIds = Set.of();
        if (currentUserId != null) {
            likedIds = likeMapper.selectList(Wrappers.<HoleLike>lambdaQuery()
                            .eq(HoleLike::getUserId, currentUserId)
                            .in(HoleLike::getPostId, posts.stream().map(HolePost::getId).toList()))
                    .stream().map(HoleLike::getPostId).collect(Collectors.toSet());
        }
        Set<Long> finalLikedIds = likedIds;
        return posts.stream().map(p -> new HolePostView(p.getId(), p.getAnonAlias(), p.getContent(),
                parseImageUrls(p.getImages()), value(p.getLikeCount()), value(p.getCommentCount()),
                finalLikedIds.contains(p.getId()), Objects.equals(p.getAuthorId(), currentUserId),
                p.getStatus(), value(p.getSensitiveHit()) == 1, p.getCreatedAt())).toList();
    }

    private AdminHolePostView adminView(HolePost post) {
        SysUser author = userMapper.selectById(post.getAuthorId());
        return new AdminHolePostView(post.getId(), post.getAuthorId(), nickname(author), studentNo(author),
                post.getAnonAlias(), post.getContent(), parseImageUrls(post.getImages()), value(post.getLikeCount()),
                value(post.getCommentCount()), post.getStatus(), value(post.getSensitiveHit()) == 1, post.getCreatedAt());
    }

    private AdminHoleCommentView adminCommentView(HoleComment c) {
        SysUser author = userMapper.selectById(c.getAuthorId());
        return new AdminHoleCommentView(c.getId(), c.getPostId(), c.getAuthorId(), nickname(author),
                studentNo(author), c.getAnonAlias(), c.getContent(), c.getParentId(), c.getStatus(),
                value(c.getSensitiveHit()) == 1, c.getCreatedAt());
    }

    private Map<Long, SysUser> authors(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
    }

    private List<String> parseImageUrls(String imagesJson) {
        if (imagesJson == null || imagesJson.isBlank()) {
            return List.of();
        }
        try {
            List<ImageRef> refs = objectMapper.readValue(imagesJson, new TypeReference<List<ImageRef>>() {
            });
            return refs.stream().map(ImageRef::url).filter(Objects::nonNull).toList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String newAlias() {
        return "匿名同学#" + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private String imageUrl(Long fileId) {
        return "/api/v1/public/files/" + fileId + "/view";
    }

    private String nickname(SysUser user) {
        if (user == null) {
            return "已注销用户";
        }
        return user.getNickname() == null || user.getNickname().isBlank() ? "同学" : user.getNickname();
    }

    private String studentNo(SysUser user) {
        return user == null ? null : user.getStudentNo();
    }

    private int value(Integer v) {
        return v == null ? 0 : v;
    }

    private record ImageRef(Long fileId, String url) {
    }
}
