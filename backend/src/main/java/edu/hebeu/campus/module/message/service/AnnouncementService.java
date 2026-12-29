package edu.hebeu.campus.module.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.service.SensitiveWordService;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementRequest;
import edu.hebeu.campus.module.message.dto.MessageDtos.AnnouncementView;
import edu.hebeu.campus.module.message.dto.MessageDtos.NotifyAnnouncement;
import edu.hebeu.campus.module.message.entity.Announcement;
import edu.hebeu.campus.module.message.entity.AnnouncementRead;
import edu.hebeu.campus.module.message.mapper.AnnouncementMapper;
import edu.hebeu.campus.module.message.mapper.AnnouncementReadMapper;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理员公告：发布（支持按学院/专业定向与重要标记、敏感词检查 + 实时推送）、
 * 全员/定向已读状态与未读数、重要公告强制提醒与后台已读统计。
 */
@Service
public class AnnouncementService {

    private static final Logger log = LoggerFactory.getLogger(AnnouncementService.class);

    private final AnnouncementMapper announcementMapper;
    private final AnnouncementReadMapper readMapper;
    private final SysUserMapper userMapper;
    private final SensitiveWordService sensitiveWordService;
    private final NotificationPushService pushService;

    public AnnouncementService(AnnouncementMapper announcementMapper,
                               AnnouncementReadMapper readMapper,
                               SysUserMapper userMapper,
                               SensitiveWordService sensitiveWordService,
                               NotificationPushService pushService) {
        this.announcementMapper = announcementMapper;
        this.readMapper = readMapper;
        this.userMapper = userMapper;
        this.sensitiveWordService = sensitiveWordService;
        this.pushService = pushService;
    }

    public AnnouncementView publish(Long senderId, AnnouncementRequest request) {
        String title = request.title().trim();
        String content = request.content().trim();
        if (sensitiveWordService.contains(title) || sensitiveWordService.contains(content)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "公告内容包含敏感词，请修改后重试");
        }
        Announcement announcement = new Announcement();
        announcement.setTitle(title);
        announcement.setContent(content);
        announcement.setSenderId(senderId);
        announcement.setTargetCollege(trimToNull(request.targetCollege()));
        announcement.setTargetMajor(trimToNull(request.targetMajor()));
        announcement.setImportant(Boolean.TRUE.equals(request.important()) ? 1 : 0);
        announcementMapper.insert(announcement);
        NotifyAnnouncement payload = new NotifyAnnouncement(NotifyAnnouncement.TYPE, announcement.getId(), title);
        if (!hasText(announcement.getTargetCollege()) && !hasText(announcement.getTargetMajor())) {
            pushService.broadcastAnnouncement(payload);
        } else {
            List<SysUser> targets = matchingUsers(announcement.getTargetCollege(), announcement.getTargetMajor());
            for (SysUser target : targets) {
                pushService.pushToUser(target.getId(), payload);
            }
        }
        return toViews(List.of(announcement), null, true, countTotalUsers(null, null)).get(0);
    }

    public PageResult<AnnouncementView> pageForUser(Long userId, long page, long size) {
        SysUser user = userMapper.selectById(userId);
        Page<Announcement> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<Announcement> query = withAudience(Wrappers.<Announcement>lambdaQuery(), user)
                .orderByDesc(Announcement::getCreatedAt, Announcement::getId);
        IPage<Announcement> result = announcementMapper.selectPage(pageParam, query);
        return new PageResult<>(toViews(result.getRecords(), userId, false, 0L), result.getTotal(),
                result.getCurrent(), result.getSize());
    }

    public AnnouncementView detailForUser(Long userId, Long id) {
        Announcement announcement = require(id);
        SysUser user = userMapper.selectById(userId);
        if (!matchesTarget(announcement, user)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        markReadInternal(userId, id);
        return toViews(List.of(announcement), userId, true, 0L).get(0);
    }

    public void markRead(Long userId, Long announcementId) {
        Announcement announcement = require(announcementId);
        SysUser user = userMapper.selectById(userId);
        if (!matchesTarget(announcement, user)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        markReadInternal(userId, announcementId);
    }

    private void markReadInternal(Long userId, Long announcementId) {
        Long exists = readMapper.selectCount(Wrappers.<AnnouncementRead>lambdaQuery()
                .eq(AnnouncementRead::getAnnouncementId, announcementId)
                .eq(AnnouncementRead::getUserId, userId));
        if (exists != null && exists > 0) {
            return;
        }
        AnnouncementRead read = new AnnouncementRead();
        read.setAnnouncementId(announcementId);
        read.setUserId(userId);
        read.setReadAt(LocalDateTime.now());
        try {
            readMapper.insert(read);
        } catch (DuplicateKeyException ignored) {
            // 并发重复标记已读，忽略
        }
    }

    public long unreadCount(Long userId) {
        SysUser user = userMapper.selectById(userId);
        List<Announcement> all = announcementMapper.selectList(withAudience(Wrappers.<Announcement>lambdaQuery(), user));
        if (all == null || all.isEmpty()) {
            return 0;
        }
        Set<Long> readIds = readMapper.selectList(Wrappers.<AnnouncementRead>lambdaQuery()
                        .eq(AnnouncementRead::getUserId, userId))
                .stream().map(AnnouncementRead::getAnnouncementId).collect(Collectors.toSet());
        return all.stream().filter(a -> !readIds.contains(a.getId())).count();
    }

    /** 当前用户未读的重要公告（登录后前端强制弹窗提醒） */
    public List<AnnouncementView> importantUnread(Long userId) {
        SysUser user = userMapper.selectById(userId);
        List<Announcement> important = announcementMapper.selectList(withAudience(Wrappers.<Announcement>lambdaQuery(), user)
                .eq(Announcement::getImportant, 1)
                .orderByDesc(Announcement::getCreatedAt, Announcement::getId));
        if (important == null || important.isEmpty()) {
            return List.of();
        }
        Set<Long> readIds = readMapper.selectList(Wrappers.<AnnouncementRead>lambdaQuery()
                        .eq(AnnouncementRead::getUserId, userId))
                .stream().map(AnnouncementRead::getAnnouncementId).collect(Collectors.toSet());
        List<Announcement> unread = important.stream().filter(a -> !readIds.contains(a.getId())).toList();
        return toViews(unread, userId, true, 0L);
    }

    public PageResult<AnnouncementView> pageForAdmin(long page, long size) {
        IPage<Announcement> result = selectPage(page, size);
        Long totalUsers = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStatus, "ACTIVE"));
        return new PageResult<>(toViews(result.getRecords(), null, true, totalUsers == null ? 0L : totalUsers),
                result.getTotal(), result.getCurrent(), result.getSize());
    }

    public Announcement require(Long id) {
        Announcement announcement = announcementMapper.selectById(id);
        if (announcement == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        return announcement;
    }

    public void delete(Long id) {
        require(id);
        announcementMapper.deleteById(id);
    }

    // ---------- 私有辅助 ----------

    private IPage<Announcement> selectPage(long page, long size) {
        Page<Announcement> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        return announcementMapper.selectPage(pageParam, Wrappers.<Announcement>lambdaQuery()
                .orderByDesc(Announcement::getCreatedAt, Announcement::getId));
    }

    private LambdaQueryWrapper<Announcement> withAudience(LambdaQueryWrapper<Announcement> query, SysUser user) {
        String college = user == null ? null : trimToNull(user.getCollege());
        String major = user == null ? null : trimToNull(user.getMajor());
        query.and(w -> {
            w.isNull(Announcement::getTargetCollege).or().eq(Announcement::getTargetCollege, "");
            if (college != null) {
                w.or().eq(Announcement::getTargetCollege, college);
            }
        });
        query.and(w -> {
            w.isNull(Announcement::getTargetMajor).or().eq(Announcement::getTargetMajor, "");
            if (major != null) {
                w.or().eq(Announcement::getTargetMajor, major);
            }
        });
        return query;
    }

    private boolean matchesTarget(Announcement announcement, SysUser user) {
        if (hasText(announcement.getTargetCollege())) {
            if (user == null || !announcement.getTargetCollege().trim().equalsIgnoreCase(trimToNull(user.getCollege()))) {
                return false;
            }
        }
        if (hasText(announcement.getTargetMajor())) {
            if (user == null || !announcement.getTargetMajor().trim().equalsIgnoreCase(trimToNull(user.getMajor()))) {
                return false;
            }
        }
        return true;
    }

    private List<SysUser> matchingUsers(String college, String major) {
        LambdaQueryWrapper<SysUser> query = Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStatus, "ACTIVE");
        if (hasText(college)) {
            query.eq(SysUser::getCollege, college.trim());
        }
        if (hasText(major)) {
            query.eq(SysUser::getMajor, major.trim());
        }
        List<SysUser> users = userMapper.selectList(query);
        return users == null ? List.of() : users;
    }

    private long countTotalUsers(String college, String major) {
        LambdaQueryWrapper<SysUser> query = Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStatus, "ACTIVE");
        if (hasText(college)) {
            query.eq(SysUser::getCollege, college.trim());
        }
        if (hasText(major)) {
            query.eq(SysUser::getMajor, major.trim());
        }
        Long count = userMapper.selectCount(query);
        return count == null ? 0 : count;
    }

    private List<AnnouncementView> toViews(List<Announcement> list, Long userId, boolean withContent, Long totalUsers) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(Announcement::getId).toList();
        Set<Long> readIds = new HashSet<>();
        List<AnnouncementRead> reads = readMapper.selectList(Wrappers.<AnnouncementRead>lambdaQuery()
                .in(AnnouncementRead::getAnnouncementId, ids));
        if (reads == null) {
            reads = List.of();
        }
        if (userId != null) {
            reads.stream().filter(r -> Objects.equals(r.getUserId(), userId))
                    .forEach(r -> readIds.add(r.getAnnouncementId()));
        }
        Map<Long, Long> readCounts = reads.stream()
                .collect(Collectors.groupingBy(AnnouncementRead::getAnnouncementId, Collectors.counting()));

        Set<Long> senderIds = list.stream().map(Announcement::getSenderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nicknames = senderIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(senderIds).stream().collect(Collectors.toMap(SysUser::getId,
                u -> u.getNickname() == null || u.getNickname().isBlank() ? "管理员" : u.getNickname(), (a, b) -> a));

        return list.stream().map(a -> {
            Long total = null;
            if (userId == null && withContent) {
                // 管理端：定向公告按匹配的启用用户数统计总人数
                if (hasText(a.getTargetCollege()) || hasText(a.getTargetMajor())) {
                    total = countTotalUsers(a.getTargetCollege(), a.getTargetMajor());
                } else if (totalUsers != null && totalUsers != 0L) {
                    total = totalUsers;
                }
            }
            return new AnnouncementView(a.getId(), a.getTitle(), withContent ? a.getContent() : null,
                    a.getSenderId(), nicknames.getOrDefault(a.getSenderId(), "管理员"),
                    readIds.contains(a.getId()), readCounts.getOrDefault(a.getId(), 0L),
                    total, a.getCreatedAt(),
                    a.getTargetCollege(), a.getTargetMajor(),
                    a.getImportant() != null && a.getImportant() == 1);
        }).toList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
