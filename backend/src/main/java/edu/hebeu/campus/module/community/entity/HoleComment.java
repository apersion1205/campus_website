package edu.hebeu.campus.module.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hole_comment")
public class HoleComment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long postId;
    /** 真实作者 ID，仅后台可见 */
    private Long authorId;
    private String anonAlias;
    private String content;
    private Long parentId;
    /** PUBLISHED / PENDING / HIDDEN */
    private String status;
    private Integer sensitiveHit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
