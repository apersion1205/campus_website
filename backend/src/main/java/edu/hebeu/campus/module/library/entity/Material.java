package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;

@Data
@TableName("material")
public class Material {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String contentMd;
    /** COURSE 课程资料 / RESOURCE 资源分享 */
    private String category;
    private Long courseId;
    private Long uploaderId;
    /** USER 用户上传 / CRAWLER 开源抓取 */
    private String origin;
    /** 外部来源原始链接（抓取去重） */
    private String sourceUrl;
    /** 外部来源名称（如 GitHub 仓库） */
    private String sourceName;
    /** 开源许可证（SPDX 标识） */
    private String license;
    /** PENDING / APPROVED / REJECTED / HIDDEN */
    private String status;
    private String reviewRemark;
    private Long reviewerId;
    private BigDecimal ratingAvg;
    private Integer ratingCount;
    private Integer commentCount;
    private Integer viewCount;
    private Integer likeCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
