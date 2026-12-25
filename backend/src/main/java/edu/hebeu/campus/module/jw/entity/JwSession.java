package edu.hebeu.campus.module.jw.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("jw_session")
public class JwSession {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** zf-v9 / mock */
    private String adapter;
    /** AES-GCM 加密的会话 JSON（含 Cookie），不落明文 */
    private String sessionData;
    private LocalDateTime expireAt;
    /** 0 / 1 是否每日自动同步考试 */
    private Integer autoSync;
    private LocalDateTime lastSyncAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
