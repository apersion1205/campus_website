package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("feedback")
public class Feedback {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** BUG / SUGGESTION / REPORT / OTHER */
    private String type;
    private String title;
    private String content;
    private String targetType;
    private Long targetId;
    private String contact;
    /** PENDING / PROCESSING / RESOLVED / REJECTED / CLOSED */
    private String status;
    private String adminReply;
    private Long handlerId;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
