package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
import java.time.LocalDate;

@Data
@TableName("notice")
public class Notice {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sourceId;
    private String category;
    private String title;
    private LocalDate publishTime;
    private String originalUrl;
    private String contentHtml;
    private String attachments;
    /** CRAWLED / MANUAL */
    private String origin;
    /** PENDING / PUBLISHED / HIDDEN / IGNORED */
    private String status;
    private Long reviewerId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
