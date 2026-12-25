package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.module.calendar.entity.CompetitionApplication;
import edu.hebeu.campus.module.calendar.mapper.CompetitionApplicationMapper;
import edu.hebeu.campus.module.community.entity.HoleComment;
import edu.hebeu.campus.module.community.entity.HolePost;
import edu.hebeu.campus.module.community.mapper.HoleCommentMapper;
import edu.hebeu.campus.module.community.mapper.HolePostMapper;
import edu.hebeu.campus.module.library.entity.Feedback;
import edu.hebeu.campus.module.library.entity.LearningPlatform;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.entity.Notice;
import edu.hebeu.campus.module.library.mapper.FeedbackMapper;
import edu.hebeu.campus.module.library.mapper.LearningPlatformMapper;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.mapper.NoticeMapper;
import edu.hebeu.campus.module.system.dto.AdminDtos.DashboardStats;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 管理后台仪表盘：各内容模块待审核数量与今日新增统计。
 */
@Service
public class DashboardService {

    public static final String PENDING = "PENDING";

    private final SysUserMapper userMapper;
    private final MaterialMapper materialMapper;
    private final MaterialCommentMapper commentMapper;
    private final CompetitionApplicationMapper competitionApplicationMapper;
    private final NoticeMapper noticeMapper;
    private final LearningPlatformMapper platformMapper;
    private final FeedbackMapper feedbackMapper;
    private final HolePostMapper holePostMapper;
    private final HoleCommentMapper holeCommentMapper;

    public DashboardService(SysUserMapper userMapper,
                            MaterialMapper materialMapper,
                            MaterialCommentMapper commentMapper,
                            CompetitionApplicationMapper competitionApplicationMapper,
                            NoticeMapper noticeMapper,
                            LearningPlatformMapper platformMapper,
                            FeedbackMapper feedbackMapper,
                            HolePostMapper holePostMapper,
                            HoleCommentMapper holeCommentMapper) {
        this.userMapper = userMapper;
        this.materialMapper = materialMapper;
        this.commentMapper = commentMapper;
        this.competitionApplicationMapper = competitionApplicationMapper;
        this.noticeMapper = noticeMapper;
        this.platformMapper = platformMapper;
        this.feedbackMapper = feedbackMapper;
        this.holePostMapper = holePostMapper;
        this.holeCommentMapper = holeCommentMapper;
    }

    public DashboardStats stats() {
        LocalDate today = LocalDate.now();
        long todayNewUsers = count(userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .ge(SysUser::getCreatedAt, today.atStartOfDay())));
        return new DashboardStats(
                count(userMapper.selectCount(Wrappers.<SysUser>lambdaQuery())),
                todayNewUsers,
                count(materialMapper.selectCount(Wrappers.<Material>lambdaQuery().eq(Material::getStatus, PENDING))),
                count(commentMapper.selectCount(Wrappers.<MaterialComment>lambdaQuery().eq(MaterialComment::getStatus, PENDING))),
                count(competitionApplicationMapper.selectCount(Wrappers.<CompetitionApplication>lambdaQuery()
                        .eq(CompetitionApplication::getStatus, PENDING))),
                count(noticeMapper.selectCount(Wrappers.<Notice>lambdaQuery().eq(Notice::getStatus, PENDING))),
                count(platformMapper.selectCount(Wrappers.<LearningPlatform>lambdaQuery()
                        .eq(LearningPlatform::getStatus, PENDING))),
                count(feedbackMapper.selectCount(Wrappers.<Feedback>lambdaQuery().eq(Feedback::getStatus, PENDING))),
                count(holePostMapper.selectCount(Wrappers.<HolePost>lambdaQuery().eq(HolePost::getStatus, PENDING))),
                count(holeCommentMapper.selectCount(Wrappers.<HoleComment>lambdaQuery().eq(HoleComment::getStatus, PENDING))),
                count(materialMapper.selectCount(Wrappers.<Material>lambdaQuery())),
                count(holePostMapper.selectCount(Wrappers.<HolePost>lambdaQuery())),
                count(noticeMapper.selectCount(Wrappers.<Notice>lambdaQuery())),
                count(feedbackMapper.selectCount(Wrappers.<Feedback>lambdaQuery()))
        );
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }
}
