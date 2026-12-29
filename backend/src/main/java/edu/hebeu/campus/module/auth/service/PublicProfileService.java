package edu.hebeu.campus.module.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.PublicProfileDtos.PublicCommentView;
import edu.hebeu.campus.module.auth.dto.PublicProfileDtos.PublicMaterialView;
import edu.hebeu.campus.module.auth.dto.PublicProfileDtos.PublicProfileView;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialComment;
import edu.hebeu.campus.module.library.mapper.MaterialCommentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.service.CommentService;
import edu.hebeu.campus.module.library.service.CourseService;
import edu.hebeu.campus.module.library.service.MaterialService;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户公开主页：展示昵称、头像、签名、学院/专业与公开的资料/评论动态，不暴露隐私字段。
 */
@Service
public class PublicProfileService {

    private static final int RECENT_LIMIT = 10;

    private final SysUserMapper userMapper;
    private final MaterialMapper materialMapper;
    private final MaterialCommentMapper commentMapper;
    private final CourseService courseService;

    public PublicProfileService(SysUserMapper userMapper,
                                MaterialMapper materialMapper,
                                MaterialCommentMapper commentMapper,
                                CourseService courseService) {
        this.userMapper = userMapper;
        this.materialMapper = materialMapper;
        this.commentMapper = commentMapper;
        this.courseService = courseService;
    }

    public PublicProfileView profile(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        List<Material> approvedMaterials = materialMapper.selectList(Wrappers.<Material>lambdaQuery()
                .eq(Material::getUploaderId, userId)
                .eq(Material::getStatus, MaterialService.STATUS_APPROVED)
                .orderByDesc(Material::getUpdatedAt, Material::getId));
        List<MaterialComment> approvedComments = commentMapper.selectList(Wrappers.<MaterialComment>lambdaQuery()
                .eq(MaterialComment::getUserId, userId)
                .eq(MaterialComment::getStatus, CommentService.STATUS_APPROVED)
                .orderByDesc(MaterialComment::getCreatedAt, MaterialComment::getId));

        long materialCount = approvedMaterials.size();
        long commentCount = approvedComments.size();
        long receivedLikes = approvedMaterials.stream()
                .map(Material::getLikeCount)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue).sum()
                + approvedComments.stream()
                .map(MaterialComment::getLikeCount)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue).sum();

        List<Material> recentMaterials = approvedMaterials.stream().limit(RECENT_LIMIT).toList();
        Set<Long> courseIds = recentMaterials.stream().map(Material::getCourseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> courseNames = courseService.courseNames(courseIds);
        List<PublicMaterialView> materialViews = recentMaterials.stream()
                .map(m -> new PublicMaterialView(m.getId(), m.getTitle(), m.getCategory(),
                        m.getCourseId() == null ? null : courseNames.get(m.getCourseId()),
                        m.getRatingAvg(), m.getLikeCount() == null ? 0 : m.getLikeCount(),
                        m.getCommentCount() == null ? 0 : m.getCommentCount(), m.getUpdatedAt()))
                .toList();

        List<MaterialComment> recentComments = approvedComments.stream().limit(RECENT_LIMIT).toList();
        Set<Long> materialIds = recentComments.stream().map(MaterialComment::getMaterialId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> materialTitles = materialIds.isEmpty() ? Map.of()
                : materialMapper.selectBatchIds(materialIds).stream()
                .collect(Collectors.toMap(Material::getId, m -> m.getTitle() == null ? "资料" : m.getTitle(), (a, b) -> a));
        List<PublicCommentView> commentViews = recentComments.stream()
                .map(c -> new PublicCommentView(c.getId(), c.getMaterialId(),
                        materialTitles.getOrDefault(c.getMaterialId(), "资料"), c.getContent(), c.getCreatedAt()))
                .toList();

        boolean showCollegeMajor = user.getShowCollegeMajor() == null || user.getShowCollegeMajor() != 0;
        boolean showActivity = user.getShowActivity() == null || user.getShowActivity() != 0;
        return new PublicProfileView(user.getId(), user.getNickname(), user.getAvatarUrl(),
                user.getSignature(),
                showCollegeMajor ? user.getCollege() : null,
                showCollegeMajor ? user.getMajor() : null,
                user.getCreatedAt(),
                materialCount, commentCount, receivedLikes,
                showActivity ? materialViews : List.of(),
                showActivity ? commentViews : List.of());
    }
}
