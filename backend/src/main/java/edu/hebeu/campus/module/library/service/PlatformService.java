package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.PlatformRequest;
import edu.hebeu.campus.module.library.entity.LearningPlatform;
import edu.hebeu.campus.module.library.mapper.LearningPlatformMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 学习平台：公开列表、用户申请添加、管理员审核。
 */
@Service
public class PlatformService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private final LearningPlatformMapper mapper;

    public PlatformService(LearningPlatformMapper mapper) {
        this.mapper = mapper;
    }

    public List<LearningPlatform> listApproved() {
        return mapper.selectList(Wrappers.<LearningPlatform>lambdaQuery()
                .eq(LearningPlatform::getStatus, STATUS_APPROVED)
                .orderByAsc(LearningPlatform::getSortOrder, LearningPlatform::getId));
    }

    public LearningPlatform submit(Long userId, PlatformRequest request) {
        LearningPlatform platform = new LearningPlatform();
        platform.setName(request.name().trim());
        platform.setDescription(blankToNull(request.description()));
        platform.setUrl(request.url().trim());
        platform.setIconUrl(blankToNull(request.iconUrl()));
        platform.setSubmittedBy(userId);
        platform.setStatus(STATUS_PENDING);
        platform.setSortOrder(0);
        mapper.insert(platform);
        return platform;
    }

    public List<LearningPlatform> mine(Long userId) {
        return mapper.selectList(Wrappers.<LearningPlatform>lambdaQuery()
                .eq(LearningPlatform::getSubmittedBy, userId)
                .orderByDesc(LearningPlatform::getCreatedAt, LearningPlatform::getId));
    }

    public List<LearningPlatform> listForAdmin(String status) {
        LambdaQueryWrapper<LearningPlatform> query = Wrappers.<LearningPlatform>lambdaQuery()
                .orderByDesc(LearningPlatform::getCreatedAt, LearningPlatform::getId);
        if (status != null && !status.isBlank()) {
            query.eq(LearningPlatform::getStatus, status);
        }
        return mapper.selectList(query);
    }

    public LearningPlatform approve(Long id, Long reviewerId) {
        LearningPlatform platform = require(id);
        if (!STATUS_PENDING.equals(platform.getStatus()) && !STATUS_REJECTED.equals(platform.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "当前状态不能审核通过");
        }
        platform.setStatus(STATUS_APPROVED);
        platform.setReviewerId(reviewerId);
        mapper.updateById(platform);
        return platform;
    }

    public LearningPlatform reject(Long id, Long reviewerId) {
        LearningPlatform platform = require(id);
        if (!STATUS_PENDING.equals(platform.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的申请可以驳回");
        }
        platform.setStatus(STATUS_REJECTED);
        platform.setReviewerId(reviewerId);
        mapper.updateById(platform);
        return platform;
    }

    public LearningPlatform hide(Long id, Long reviewerId) {
        LearningPlatform platform = require(id);
        platform.setStatus(STATUS_HIDDEN);
        platform.setReviewerId(reviewerId);
        mapper.updateById(platform);
        return platform;
    }

    private LearningPlatform require(Long id) {
        LearningPlatform platform = mapper.selectById(id);
        if (platform == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "学习平台不存在");
        }
        return platform;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
