package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.dto.LibraryDtos.LikeResult;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.entity.MaterialCommentLike;
import edu.hebeu.campus.module.library.mapper.MaterialCommentLikeMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.message.service.MessageService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 资料评论：发表（命中敏感词进入待审核，否则直接展示）、回复、点赞、删除本人评论与管理员审核。
 */
@Service
public class CommentService {

    private static final Logger log = LoggerFactory.getLogger(CommentService.class);

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private final MaterialCommentMapper commentMapper;
    private final MaterialMapper materialMapper;
    private final SensitiveWordService sensitiveWordService;
    private final SysUserMapper userMapper;
    private final MaterialCommentLikeMapper commentLikeMapper;
    private final MessageService messageService;

    public CommentService(MaterialCommentMapper commentMapper,
                          MaterialMapper materialMapper,
                          SensitiveWordService sensitiveWordService,
                          SysUserMapper userMapper,
                          MaterialCommentLikeMapper commentLikeMapper,
                          MessageService messageService) {
        this.commentMapper = commentMapper;
        this.materialMapper = materialMapper;
        this.sensitiveWordService = sensitiveWordService;
        this.userMapper = userMapper;
        this.commentLikeMapper = commentLikeMapper;
        this.messageService = messageService;
    }

    public MaterialComment add(Long userId, Long materialId, String content, Long parentId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || !MaterialService.STATUS_APPROVED.equals(material.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资料不存在或尚未通过审核");
        }
        if (content == null || content.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "评论内容不能为空");
        }
        if (content.length() > 1000) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "评论最多 1000 字");
        }
        if (parentId != null) {
            MaterialComment parent = commentMapper.selectById(parentId);
            if (parent == null || !parent.getMaterialId().equals(materialId)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "回复的评论不存在");
            }
        }
        boolean hit = sensitiveWordService.contains(content);
        MaterialComment comment = new MaterialComment();
        comment.setMaterialId(materialId);
        comment.setUserId(userId);
        comment.setParentId(parentId);
        comment.setContent(content.trim());
        // 未命中敏感词的评论直接发布，命中敏感词的进入待审核队列
        comment.setStatus(hit ? STATUS_PENDING : STATUS_APPROVED);
        comment.setSensitiveHit(hit ? 1 : 0);
        commentMapper.insert(comment);
        if (STATUS_APPROVED.equals(comment.getStatus())) {
            materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                    .eq(Material::getId, materialId)
                    .setSql("comment_count = comment_count + 1"));
        }
        return comment;
    }

    /** 新增评论并返回视图（含作者、回复目标、审核状态，并向被回复者/资料上传者发送站内通知） */
    public CommentView addView(Long userId, Long materialId, String content, Long parentId) {
        MaterialComment comment = add(userId, materialId, content, parentId);
        SysUser user = userMapper.selectById(userId);
        String nickname = displayName(user);
        String avatarUrl = user == null ? null : user.getAvatarUrl();
        MaterialComment parent = comment.getParentId() == null ? null : commentMapper.selectById(comment.getParentId());
        Long replyToUserId = parent == null ? null : parent.getUserId();
        String replyToNickname = parent == null ? null : displayName(userMapper.selectById(parent.getUserId()));
        if (STATUS_APPROVED.equals(comment.getStatus())) {
            notifyRelated(comment, parent);
        }
        return new CommentView(comment.getId(), comment.getUserId(), nickname, avatarUrl, comment.getParentId(),
                replyToUserId, replyToNickname, comment.getContent(), comment.getStatus(), comment.getSensitiveHit(),
                comment.getLikeCount() == null ? 0 : comment.getLikeCount(), false, true, comment.getCreatedAt());
    }

    public List<CommentView> listForAdmin(String status) {
        var query = Wrappers.<MaterialComment>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(MaterialComment::getStatus, status);
        }
        query.orderByDesc(MaterialComment::getSensitiveHit, MaterialComment::getCreatedAt, MaterialComment::getId);
        List<MaterialComment> list = commentMapper.selectList(query);
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = list.stream().map(MaterialComment::getUserId).collect(Collectors.toSet());
        Set<Long> parentIds = list.stream().map(MaterialComment::getParentId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, MaterialComment> parents = new HashMap<>();
        if (!parentIds.isEmpty()) {
            commentMapper.selectBatchIds(parentIds).forEach(p -> {
                parents.put(p.getId(), p);
                userIds.add(p.getUserId());
            });
        }
        Map<Long, SysUser> users = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
        return list.stream().map(c -> {
            SysUser author = users.get(c.getUserId());
            MaterialComment parent = c.getParentId() == null ? null : parents.get(c.getParentId());
            Long replyToUserId = parent == null ? null : parent.getUserId();
            String replyToNickname = parent == null ? null : displayName(users.get(parent.getUserId()));
            return new CommentView(c.getId(), c.getUserId(), displayName(author), author == null ? null : author.getAvatarUrl(),
                    c.getParentId(), replyToUserId, replyToNickname, c.getContent(), c.getStatus(), c.getSensitiveHit(),
                    c.getLikeCount() == null ? 0 : c.getLikeCount(), false, false, c.getCreatedAt());
        }).toList();
    }

    /** 评论点赞/取消点赞（幂等切换） */
    @Transactional
    public LikeResult toggleLike(Long userId, Long commentId) {
        MaterialComment comment = require(commentId);
        if (!STATUS_APPROVED.equals(comment.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "评论不存在或尚未通过审核");
        }
        MaterialCommentLike existing = commentLikeMapper.selectOne(Wrappers.<MaterialCommentLike>lambdaQuery()
                .eq(MaterialCommentLike::getCommentId, commentId)
                .eq(MaterialCommentLike::getUserId, userId));
        boolean liked;
        if (existing != null) {
            commentLikeMapper.deleteById(existing.getId());
            liked = false;
        } else {
            MaterialCommentLike like = new MaterialCommentLike();
            like.setCommentId(commentId);
            like.setUserId(userId);
            try {
                commentLikeMapper.insert(like);
            } catch (DuplicateKeyException ignored) {
                // 并发重复点赞按已点赞处理
            }
            liked = true;
        }
        Long count = commentLikeMapper.selectCount(Wrappers.<MaterialCommentLike>lambdaQuery()
                .eq(MaterialCommentLike::getCommentId, commentId));
        long total = count == null ? 0 : count;
        commentMapper.update(null, Wrappers.<MaterialComment>lambdaUpdate()
                .eq(MaterialComment::getId, commentId)
                .setSql("like_count = {0}", total));
        return new LikeResult(liked, total);
    }

    /** 删除本人评论（已发布的评论同步扣减资料评论数） */
    @Transactional
    public void deleteOwn(Long userId, Long commentId) {
        MaterialComment comment = require(commentId);
        if (!Objects.equals(comment.getUserId(), userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "评论不存在或无权删除");
        }
        boolean wasApproved = STATUS_APPROVED.equals(comment.getStatus());
        commentMapper.deleteById(commentId);
        if (wasApproved) {
            materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                    .eq(Material::getId, comment.getMaterialId())
                    .setSql("comment_count = GREATEST(comment_count - 1, 0)"));
        }
    }

    @Transactional
    public void approve(Long id) {
        MaterialComment comment = require(id);
        if (!STATUS_PENDING.equals(comment.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的评论可以审核");
        }
        comment.setStatus(STATUS_APPROVED);
        commentMapper.updateById(comment);
        materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                .eq(Material::getId, comment.getMaterialId())
                .setSql("comment_count = comment_count + 1"));
    }

    public void reject(Long id) {
        MaterialComment comment = require(id);
        if (!STATUS_PENDING.equals(comment.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的评论可以驳回");
        }
        comment.setStatus(STATUS_REJECTED);
        commentMapper.updateById(comment);
    }

    @Transactional
    public void hide(Long id) {
        MaterialComment comment = require(id);
        if (STATUS_HIDDEN.equals(comment.getStatus())) {
            return;
        }
        boolean wasApproved = STATUS_APPROVED.equals(comment.getStatus());
        comment.setStatus(STATUS_HIDDEN);
        commentMapper.updateById(comment);
        if (wasApproved) {
            materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                    .eq(Material::getId, comment.getMaterialId())
                    .setSql("comment_count = GREATEST(comment_count - 1, 0)"));
        }
    }

    private void notifyRelated(MaterialComment comment, MaterialComment parent) {
        try {
            Material material = materialMapper.selectById(comment.getMaterialId());
            if (material == null) {
                return;
            }
            SysUser author = userMapper.selectById(comment.getUserId());
            String nickname = displayName(author);
            String preview = comment.getContent().length() > 60
                    ? comment.getContent().substring(0, 60) + "…" : comment.getContent();
            String title = material.getTitle() == null ? "资料" : material.getTitle();
            if (parent != null) {
                Long target = parent.getUserId();
                if (target != null && !Objects.equals(target, comment.getUserId())) {
                    messageService.sendSystemMessage(comment.getUserId(), target,
                            "【评论回复】" + nickname + " 回复了你在资料「" + title + "」下的评论：" + preview);
                }
            } else if (material.getUploaderId() != null && material.getUploaderId() > 0
                    && !Objects.equals(material.getUploaderId(), comment.getUserId())
                    && !"CRAWLER".equals(material.getOrigin())) {
                messageService.sendSystemMessage(comment.getUserId(), material.getUploaderId(),
                        "【资料评论】" + nickname + " 评论了你的资料「" + title + "」：" + preview);
            }
        } catch (Exception ex) {
            log.warn("发送评论站内通知失败 commentId={}: {}", comment.getId(), ex.getMessage());
        }
    }

    private static String displayName(SysUser user) {
        return user == null || user.getNickname() == null || user.getNickname().isBlank() ? "同学" : user.getNickname();
    }

    private MaterialComment require(Long id) {
        MaterialComment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "评论不存在");
        }
        return comment;
    }
}
