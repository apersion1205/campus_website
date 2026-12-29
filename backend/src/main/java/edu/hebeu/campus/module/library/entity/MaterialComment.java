package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("material_comment")
public class MaterialComment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long materialId;
    private Long userId;
    private Long parentId;
    private String content;
    /** PENDING / APPROVED / REJECTED / HIDDEN */
    private String status;
    private Integer sensitiveHit;
    private Integer likeCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
