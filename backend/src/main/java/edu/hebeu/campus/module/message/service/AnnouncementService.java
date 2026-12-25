package edu.hebeu.campus.module.message.service;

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
 * 管理员公告：发布（敏感词检查 + WebSocket 广播）、全员已读状态与未读数、后台已读统计。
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
        announcementMapper.insert(announcement);
        pushService.broadcastAnnouncement(new NotifyAnnouncement(NotifyAnnouncement.TYPE, announcement.getId(), title));
        return toViews(List.of(announcement), null, true, 0L).get(0);
    }

    public PageResult<AnnouncementView> pageForUser(Long userId, long page, long size) {
        IPage<Announcement> result = selectPage(page, size);
        return new PageResult<>(toViews(result.getRecords(), userId, false, 0L), result.getTotal(),
                result.getCurrent(), result.getSize());
    }

    public AnnouncementView detailForUser(Long userId, Long id) {
        Announcement announcement = require(id);
        markRead(userId, id);
        return toViews(List.of(announcement), userId, true, 0L).get(0);
    }

    public void markRead(Long userId, Long announcementId) {
        require(announcementId);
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
        List<Announcement> all = announcementMapper.selectList(Wrappers.<Announcement>lambdaQuery());
        if (all.isEmpty()) {
            return 0;
        }
        Set<Long> readIds = readMapper.selectList(Wrappers.<AnnouncementRead>lambdaQuery()
                        .eq(AnnouncementRead::getUserId, userId))
                .stream().map(AnnouncementRead::getAnnouncementId).collect(Collectors.toSet());
        return all.stream().filter(a -> !readIds.contains(a.getId())).count();
    }

    public PageResult<AnnouncementView> pageForAdmin(long page, long size) {
        IPage<Announcement> result = selectPage(page, size);
        Long totalUsers = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery());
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

    private List<AnnouncementView> toViews(List<Announcement> list, Long userId, boolean withContent, Long totalUsers) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(Announcement::getId).toList();
        Set<Long> readIds = new HashSet<>();
        Map<Long, Long> readCounts = Map.of();
        List<AnnouncementRead> reads = readMapper.selectList(Wrappers.<AnnouncementRead>lambdaQuery()
                .in(AnnouncementRead::getAnnouncementId, ids));
        if (userId != null) {
            reads.stream().filter(r -> Objects.equals(r.getUserId(), userId))
                    .forEach(r -> readIds.add(r.getAnnouncementId()));
        }
        readCounts = reads.stream().collect(Collectors.groupingBy(AnnouncementRead::getAnnouncementId, Collectors.counting()));

        Set<Long> senderIds = list.stream().map(Announcement::getSenderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nicknames = senderIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(senderIds).stream().collect(Collectors.toMap(SysUser::getId,
                u -> u.getNickname() == null || u.getNickname().isBlank() ? "管理员" : u.getNickname(), (a, b) -> a));

        final Map<Long, Long> finalReadCounts = readCounts;
        return list.stream().map(a -> new AnnouncementView(a.getId(), a.getTitle(), withContent ? a.getContent() : null,
                a.getSenderId(), nicknames.getOrDefault(a.getSenderId(), "管理员"),
                readIds.contains(a.getId()), finalReadCounts.getOrDefault(a.getId(), 0L),
                totalUsers == null || totalUsers == 0L ? null : totalUsers, a.getCreatedAt())).toList();
    }
}
