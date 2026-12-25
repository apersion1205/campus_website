-- V11: 教务会话绑定（正方 V9 适配器使用；session_data 为 AES-GCM 密文）

CREATE TABLE jw_session
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
    adapter       VARCHAR(32)     NOT NULL DEFAULT 'zf-v9' COMMENT '适配器：zf-v9 / mock',
    session_data  TEXT            NULL COMMENT '教务会话数据（AES-GCM 加密 JSON，含 Cookie，不落明文）',
    expire_at     DATETIME        NULL COMMENT '会话过期时间',
    auto_sync     TINYINT         NOT NULL DEFAULT 0 COMMENT '是否每日自动更新考试安排',
    last_sync_at  DATETIME        NULL COMMENT '最近一次自动同步时间',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_jw_session_user_adapter (user_id, adapter)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '教务会话绑定';
