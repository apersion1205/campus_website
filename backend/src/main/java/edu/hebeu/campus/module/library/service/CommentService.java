package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.CommentView;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 资料评论：用户发表（默认待审核，命中敏感词自动标记）与管理员审核。
 */
@Service
public class CommentService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private final MaterialCommentMapper commentMapper;
    private final MaterialMapper materialMapper;
    private final SensitiveWordService sensitiveWordService;
    private final SysUserMapper userMapper;

    public CommentService(MaterialCommentMapper commentMapper,
                          MaterialMapper materialMapper,
                          SensitiveWordService sensitiveWordService,
                          SysUserMapper userMapper) {
        this.commentMapper = commentMapper;
        this.materialMapper = materialMapper;
        this.sensitiveWordService = sensitiveWordService;
        this.userMapper = userMapper;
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

    /** 新增评论并返回视图（含作者昵称与审核状态） */
    public CommentView addView(Long userId, Long materialId, String content, Long parentId) {
        MaterialComment comment = add(userId, materialId, content, parentId);
        SysUser user = userMapper.selectById(userId);
        String nickname = user == null || user.getNickname() == null || user.getNickname().isBlank()
                ? "同学" : user.getNickname();
        return new CommentView(comment.getId(), comment.getUserId(), nickname, comment.getParentId(),
                comment.getContent(), comment.getStatus(), comment.getSensitiveHit(), comment.getCreatedAt());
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
        Map<Long, String> nicknames = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u.getNickname() == null ? "同学" : u.getNickname(), (a, b) -> a));
        return list.stream().map(c -> new CommentView(c.getId(), c.getUserId(), nicknames.getOrDefault(c.getUserId(), "同学"),
                c.getParentId(), c.getContent(), c.getStatus(), c.getSensitiveHit(), c.getCreatedAt())).toList();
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

    private MaterialComment require(Long id) {
        MaterialComment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "评论不存在");
        }
        return comment;
    }
}
