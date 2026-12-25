package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackHandleRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackRequest;
import edu.hebeu.campus.module.library.dto.LibraryDtos.FeedbackView;
import edu.hebeu.campus.module.library.entity.Feedback;
import edu.hebeu.campus.module.library.mapper.FeedbackMapper;
import edu.hebeu.campus.module.message.service.MessageService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 反馈与举报：任何人可提交，登录用户可查看自己的反馈，管理员处理并回复。
 * 管理员填写回复时通过站内信私信通知提交者（复用消息模块的会话与 WebSocket 推送）。
 */
@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);
    private static final Map<String, String> STATUS_LABEL = Map.of(
            "PENDING", "待处理", "PROCESSING", "处理中", "RESOLVED", "已解决", "REJECTED", "已驳回", "CLOSED", "已关闭");

    public static final String STATUS_PENDING = "PENDING";

    private final FeedbackMapper mapper;
    private final SysUserMapper userMapper;
    private final MessageService messageService;

    public FeedbackService(FeedbackMapper mapper, SysUserMapper userMapper, MessageService messageService) {
        this.mapper = mapper;
        this.userMapper = userMapper;
        this.messageService = messageService;
    }

    public FeedbackView submit(Long userId, FeedbackRequest request) {
        Feedback feedback = new Feedback();
        feedback.setUserId(userId);
        feedback.setType(request.type());
        feedback.setTitle(request.title().trim());
        feedback.setContent(request.content());
        feedback.setTargetType(blankToNull(request.targetType()));
        feedback.setTargetId(request.targetId());
        feedback.setContact(blankToNull(request.contact()));
        feedback.setStatus(STATUS_PENDING);
        mapper.insert(feedback);
        return toViews(List.of(feedback)).get(0);
    }

    public List<FeedbackView> mine(Long userId) {
        return toViews(mapper.selectList(Wrappers.<Feedback>lambdaQuery()
                .eq(Feedback::getUserId, userId)
                .orderByDesc(Feedback::getCreatedAt, Feedback::getId)));
    }

    public List<FeedbackView> list(String status, String type) {
        LambdaQueryWrapper<Feedback> query = Wrappers.<Feedback>lambdaQuery()
                .orderByDesc(Feedback::getCreatedAt, Feedback::getId);
        if (status != null && !status.isBlank()) {
            query.eq(Feedback::getStatus, status);
        }
        if (type != null && !type.isBlank()) {
            query.eq(Feedback::getType, type);
        }
        return toViews(mapper.selectList(query));
    }

    public FeedbackView handle(Long id, Long handlerId, FeedbackHandleRequest request) {
        Feedback feedback = mapper.selectById(id);
        if (feedback == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "反馈不存在");
        }
        feedback.setStatus(request.status());
        if (request.reply() != null && !request.reply().isBlank()) {
            feedback.setAdminReply(request.reply());
        }
        feedback.setHandlerId(handlerId);
        feedback.setHandledAt(LocalDateTime.now());
        mapper.updateById(feedback);
        notifySubmitter(feedback, handlerId);
        return toViews(List.of(feedback)).get(0);
    }

    /** 反馈处理结果通过站内信通知提交者；通知失败不影响反馈处理本身 */
    private void notifySubmitter(Feedback feedback, Long handlerId) {
        if (feedback.getUserId() == null || Objects.equals(feedback.getUserId(), handlerId)) {
            return;
        }
        try {
            String label = STATUS_LABEL.getOrDefault(feedback.getStatus(), feedback.getStatus());
            StringBuilder text = new StringBuilder("【反馈处理通知】您的反馈《")
                    .append(feedback.getTitle()).append("》状态已更新为「").append(label).append("」。");
            if (feedback.getAdminReply() != null && !feedback.getAdminReply().isBlank()) {
                text.append("回复：").append(feedback.getAdminReply());
            }
            messageService.sendSystemMessage(handlerId, feedback.getUserId(), text.toString());
        } catch (Exception ex) {
            log.warn("发送反馈处理站内信失败 feedbackId={}: {}", feedback.getId(), ex.getMessage());
        }
    }

    private List<FeedbackView> toViews(List<Feedback> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = list.stream().map(Feedback::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nicknames = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u.getNickname() == null ? "同学" : u.getNickname(), (a, b) -> a));
        return list.stream().map(f -> new FeedbackView(f.getId(), f.getUserId(),
                f.getUserId() == null ? "游客" : nicknames.getOrDefault(f.getUserId(), "同学"), f.getType(), f.getTitle(),
                f.getContent(), f.getTargetType(), f.getTargetId(), f.getContact(), f.getStatus(), f.getAdminReply(),
                f.getHandledAt(), f.getCreatedAt())).toList();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
