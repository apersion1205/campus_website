package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("paid_resource")
public class PaidResource {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String vendor;
    private String description;
    private String officialUrl;
    /** LINK_ONLY 官方链接 / PERSONAL_TOKEN 官方接口个人令牌 */
    private String credentialType;
    private String verifyUrl;
    private Integer requiresAccount;
    private Integer sortOrder;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
