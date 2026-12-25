package edu.hebeu.campus.module.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("message_attachment")
public class MessageAttachment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long messageId;
    private Long fileId;
    private Integer sortOrder;
}
