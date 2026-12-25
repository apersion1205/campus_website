package edu.hebeu.campus.module.calendar.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.ApplicationView;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionTypeRequest;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.CompetitionView;
import edu.hebeu.campus.module.calendar.entity.Competition;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.entity.CompetitionType;
import edu.hebeu.campus.module.calendar.mapper.CompetitionApplicationMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionMapper;
import edu.hebeu.campus.module.calendar.mapper.CompetitionTypeMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 竞赛：类型维护、直接发布、用户申请与审核（通过后自动生成竞赛）。
 */
@Service
public class CompetitionService {

    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_HIDDEN = "HIDDEN";
    public static final String SOURCE_ADMIN = "ADMIN";
    public static final String SOURCE_USER = "USER";
    public static final String APP_PENDING = "PENDING";
    public static final String APP_APPROVED = "APPROVED";
    public static final String APP_REJECTED = "REJECTED";

    private final CompetitionMapper competitionMapper;
    private final CompetitionTypeMapper typeMapper;
    private final CompetitionApplicationMapper applicationMapper;
    private final SysUserMapper userMapper;

    public CompetitionService(CompetitionMapper competitionMapper,
                              CompetitionTypeMapper typeMapper,
                              CompetitionApplicationMapper applicationMapper,
                              SysUserMapper userMapper) {
        this.competitionMapper = competitionMapper;
        this.typeMapper = typeMapper;
        this.applicationMapper = applicationMapper;
        this.userMapper = userMapper;
    }

    // ---------- 竞赛类型 ----------

    public List<CompetitionType> listTypes(boolean onlyEnabled) {
        LambdaQueryWrapper<CompetitionType> query = Wrappers.<CompetitionType>lambdaQuery()
                .orderByAsc(CompetitionType::getSortOrder, CompetitionType::getId);
        if (onlyEnabled) {
            query.eq(CompetitionType::getEnabled, 1);
        }
        return typeMapper.selectList(query);
    }

    public CompetitionType createType(CompetitionTypeRequest request) {
        String name = request.name().trim();
        if (typeMapper.selectCount(Wrappers.<CompetitionType>lambdaQuery().eq(CompetitionType::getName, name)) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "竞赛类型已存在");
        }
        CompetitionType type = new CompetitionType();
        type.setName(name);
        type.setColor(blankToNull(request.color()));
        type.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        type.setEnabled(Boolean.FALSE.equals(request.enabled()) ? 0 : 1);
        typeMapper.insert(type);
        return type;
    }

    public CompetitionType updateType(Long id, CompetitionTypeRequest request) {
        CompetitionType type = requireType(id);
        String name = request.name().trim();
        Long duplicated = typeMapper.selectCount(Wrappers.<CompetitionType>lambdaQuery()
                .eq(CompetitionType::getName, name).ne(CompetitionType::getId, id));
        if (duplicated != null && duplicated > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "竞赛类型已存在");
        }
        type.setName(name);
        type.setColor(blankToNull(request.color()));
        if (request.sortOrder() != null) {
            type.setSortOrder(request.sortOrder());
        }
        if (request.enabled() != null) {
            type.setEnabled(request.enabled() ? 1 : 0);
        }
        typeMapper.updateById(type);
        return type;
    }

    public void deleteType(Long id) {
        requireType(id);
        Long used = competitionMapper.selectCount(Wrappers.<Competition>lambdaQuery().eq(Competition::getTypeId, id));
        if (used != null && used > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "该类型下已有竞赛，无法删除，可改为停用");
        }
        typeMapper.deleteById(id);
    }

    // ---------- 竞赛（公开查询 / 管理端维护） ----------

    public List<CompetitionView> listPublished(LocalDateTime start, LocalDateTime end, Long typeId) {
        LambdaQueryWrapper<Competition> query = Wrappers.<Competition>lambdaQuery()
                .eq(Competition::getStatus, STATUS_PUBLISHED);
        if (start != null && end != null) {
            query.le(Competition::getStartTime, end).ge(Competition::getEndTime, start);
        }
        if (typeId != null) {
            query.eq(Competition::getTypeId, typeId);
        }
        query.orderByAsc(Competition::getStartTime, Competition::getId);
        return toViews(competitionMapper.selectList(query));
    }

    /** 管理端：全部竞赛（含已下架），按开始时间倒序 */
    public List<CompetitionView> listAll() {
        List<Competition> list = competitionMapper.selectList(Wrappers.<Competition>lambdaQuery()
                .orderByDesc(Competition::getStartTime, Competition::getId));
        return toViews(list);
    }

    public Competition create(CompetitionRequest request) {
        validateTime(request);
        requireType(request.typeId());
        Competition competition = new Competition();
        apply(competition, request);
        competition.setSource(SOURCE_ADMIN);
        competition.setStatus(STATUS_PUBLISHED);
        competitionMapper.insert(competition);
        return competition;
    }

    public Competition update(Long id, CompetitionRequest request) {
        Competition competition = requireCompetition(id);
        validateTime(request);
        requireType(request.typeId());
        apply(competition, request);
        competitionMapper.updateById(competition);
        return competition;
    }

    public void delete(Long id) {
        requireCompetition(id);
        competitionMapper.deleteById(id);
    }

    // ---------- 竞赛申请（用户提交 / 审核） ----------

    public CompetitionApplication submitApplication(Long userId, CompetitionRequest request) {
        validateTime(request);
        requireType(request.typeId());
        CompetitionApplication application = new CompetitionApplication();
        application.setTitle(request.title().trim());
        application.setTypeId(request.typeId());
        application.setDescription(request.description());
        application.setStartTime(request.startTime());
        application.setEndTime(request.endTime());
        application.setLocation(request.location());
        application.setRegisterUrl(blankToNull(request.registerUrl()));
        application.setApplicantId(userId);
        application.setStatus(APP_PENDING);
        applicationMapper.insert(application);
        return application;
    }

    public List<ApplicationView> listMyApplications(Long userId) {
        List<CompetitionApplication> list = applicationMapper.selectList(Wrappers.<CompetitionApplication>lambdaQuery()
                .eq(CompetitionApplication::getApplicantId, userId)
                .orderByDesc(CompetitionApplication::getCreatedAt, CompetitionApplication::getId));
        return toApplicationViews(list);
    }

    public List<ApplicationView> listApplications(String status) {
        LambdaQueryWrapper<CompetitionApplication> query = Wrappers.<CompetitionApplication>lambdaQuery()
                .orderByDesc(CompetitionApplication::getCreatedAt, CompetitionApplication::getId);
        if (status != null && !status.isBlank()) {
            query.eq(CompetitionApplication::getStatus, status);
        }
        return toApplicationViews(applicationMapper.selectList(query));
    }

    @Transactional
    public Competition approve(Long applicationId, Long reviewerId, String remark) {
        CompetitionApplication application = requireApplication(applicationId);
        if (!APP_PENDING.equals(application.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "该申请已处理，不能重复审核");
        }
        Competition competition = new Competition();
        competition.setTitle(application.getTitle());
        competition.setTypeId(application.getTypeId());
        competition.setDescription(application.getDescription());
        competition.setStartTime(application.getStartTime());
        competition.setEndTime(application.getEndTime());
        competition.setLocation(application.getLocation());
        competition.setRegisterUrl(application.getRegisterUrl());
        competition.setSource(SOURCE_USER);
        competition.setSubmitterId(application.getApplicantId());
        competition.setStatus(STATUS_PUBLISHED);
        competitionMapper.insert(competition);

        application.setStatus(APP_APPROVED);
        application.setReviewRemark(remark);
        application.setReviewerId(reviewerId);
        application.setReviewedAt(LocalDateTime.now());
        application.setCompetitionId(competition.getId());
        applicationMapper.updateById(application);
        return competition;
    }

    @Transactional
    public void reject(Long applicationId, Long reviewerId, String remark) {
        CompetitionApplication application = requireApplication(applicationId);
        if (!APP_PENDING.equals(application.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "该申请已处理，不能重复审核");
        }
        application.setStatus(APP_REJECTED);
        application.setReviewRemark(remark);
        application.setReviewerId(reviewerId);
        application.setReviewedAt(LocalDateTime.now());
        applicationMapper.updateById(application);
    }

    // ---------- 私有辅助 ----------

    private List<CompetitionView> toViews(List<Competition> competitions) {
        if (competitions.isEmpty()) {
            return List.of();
        }
        Set<Long> typeIds = competitions.stream().map(Competition::getTypeId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CompetitionType> types = typeIds.isEmpty() ? Map.of()
                : typeMapper.selectBatchIds(typeIds).stream().collect(Collectors.toMap(CompetitionType::getId, Function.identity()));
        return competitions.stream().map(c -> {
            CompetitionType t = types.get(c.getTypeId());
            return CompetitionView.of(c, t == null ? "未分类" : t.getName(), t == null ? null : t.getColor());
        }).toList();
    }

    private List<ApplicationView> toApplicationViews(List<CompetitionApplication> applications) {
        if (applications.isEmpty()) {
            return List.of();
        }
        Set<Long> typeIds = applications.stream().map(CompetitionApplication::getTypeId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CompetitionType> types = typeIds.isEmpty() ? Map.of()
                : typeMapper.selectBatchIds(typeIds).stream().collect(Collectors.toMap(CompetitionType::getId, Function.identity()));
        Set<Long> userIds = applications.stream().map(CompetitionApplication::getApplicantId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nicknames = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u.getNickname() == null ? "" : u.getNickname()));
        return applications.stream().map(a -> {
            CompetitionType t = types.get(a.getTypeId());
            return ApplicationView.of(a, t == null ? "未分类" : t.getName(), t == null ? null : t.getColor(),
                    nicknames.getOrDefault(a.getApplicantId(), ""));
        }).toList();
    }

    private void validateTime(CompetitionRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private void apply(Competition competition, CompetitionRequest request) {
        competition.setTitle(request.title().trim());
        competition.setTypeId(request.typeId());
        competition.setDescription(request.description());
        competition.setStartTime(request.startTime());
        competition.setEndTime(request.endTime());
        competition.setLocation(request.location());
        competition.setRegisterUrl(blankToNull(request.registerUrl()));
    }

    private Competition requireCompetition(Long id) {
        Competition competition = competitionMapper.selectById(id);
        if (competition == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "竞赛不存在");
        }
        return competition;
    }

    private CompetitionType requireType(Long id) {
        CompetitionType type = typeMapper.selectById(id);
        if (type == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "竞赛类型不存在");
        }
        return type;
    }

    private CompetitionApplication requireApplication(Long id) {
        CompetitionApplication application = applicationMapper.selectById(id);
        if (application == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "竞赛申请不存在");
        }
        return application;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
