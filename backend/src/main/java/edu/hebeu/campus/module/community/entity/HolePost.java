package edu.hebeu.campus.module.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hole_post")
public class HolePost {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 真实作者 ID，仅后台可见 */
    private Long authorId;
    private String anonAlias;
    private String content;
    /** 图片列表 JSON：[{fileId,url}] */
    private String images;
    private Integer likeCount;
    private Integer commentCount;
    /** PUBLISHED / PENDING / HIDDEN */
    private String status;
    private Integer sensitiveHit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
