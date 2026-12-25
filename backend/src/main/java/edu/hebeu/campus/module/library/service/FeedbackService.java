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
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 反馈与举报：任何人可提交，登录用户可查看自己的反馈，管理员处理并回复。
 */
@Service
public class FeedbackService {

    public static final String STATUS_PENDING = "PENDING";

    private final FeedbackMapper mapper;
    private final SysUserMapper userMapper;

    public FeedbackService(FeedbackMapper mapper, SysUserMapper userMapper) {
        this.mapper = mapper;
        this.userMapper = userMapper;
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
        return toViews(List.of(feedback)).get(0);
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
