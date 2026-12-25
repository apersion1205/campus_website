package edu.hebeu.campus.module.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("conversation")
public class Conversation {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 用户 A（保证 userAId < userBId） */
    private Long userAId;
    private Long userBId;
    private LocalDateTime lastMessageAt;
    /** 1 表示该用户已删除（对自己隐藏）会话 */
    private Integer userAHidden;
    private Integer userBHidden;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
