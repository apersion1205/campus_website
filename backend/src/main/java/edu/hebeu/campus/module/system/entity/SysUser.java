package edu.hebeu.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学号（统一身份认证绑定，唯一） */
    private String studentNo;

    private String nickname;

    private String realName;

    private String college;

    private String major;

    private String avatarUrl;

    /** QQ 号 */
    private String qq;

    /** 个性签名 */
    private String signature;

    /** 公开主页是否展示学院/专业（1 是 0 否） */
    private Integer showCollegeMajor;

    /** 公开主页是否展示资料与评论动态（1 是 0 否） */
    private Integer showActivity;

    /** ACTIVE / DISABLED */
    private String status;

    /** 禁言截止时间（为空表示未禁言） */
    private LocalDateTime mutedUntil;

    private LocalDateTime lastLoginAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
