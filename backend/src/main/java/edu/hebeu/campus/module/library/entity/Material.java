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
    /** PENDING / APPROVED / REJECTED / HIDDEN */
    private String status;
    private String reviewRemark;
    private Long reviewerId;
    private BigDecimal ratingAvg;
    private Integer ratingCount;
    private Integer commentCount;
    private Integer viewCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
