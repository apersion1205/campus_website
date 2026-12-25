-- V10: 站内信（会话、消息、附件、公告与已读）与树洞社区（帖子、评论、点赞）

CREATE TABLE conversation
(
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_a_id       BIGINT UNSIGNED NOT NULL COMMENT '用户 A（保证 user_a_id < user_b_id）',
    user_b_id       BIGINT UNSIGNED NOT NULL COMMENT '用户 B',
    last_message_at DATETIME        NULL COMMENT '最后一条消息时间',
    user_a_hidden   TINYINT         NOT NULL DEFAULT 0 COMMENT '用户 A 是否删除（对自己隐藏）会话',
    user_b_hidden   TINYINT         NOT NULL DEFAULT 0 COMMENT '用户 B 是否隐藏会话',
    created_at      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_conversation_pair (user_a_id, user_b_id),
    KEY idx_conversation_b (user_b_id, last_message_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '站内信私信会话';

CREATE TABLE message
(
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    conversation_id BIGINT UNSIGNED NOT NULL COMMENT '会话 ID',
    sender_id       BIGINT UNSIGNED NOT NULL COMMENT '发送者',
    receiver_id     BIGINT UNSIGNED NOT NULL COMMENT '接收者',
    content         VARCHAR(2000)   NOT NULL DEFAULT '' COMMENT '文本内容',
    read_at         DATETIME        NULL COMMENT '接收者已读时间',
    created_at      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_message_conversation (conversation_id, id),
    KEY idx_message_receiver_unread (receiver_id, read_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '站内信私信消息';

CREATE TABLE message_attachment
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    message_id BIGINT UNSIGNED NOT NULL COMMENT '消息 ID',
    file_id    BIGINT UNSIGNED NOT NULL COMMENT '文件 ID',
    sort_order INT             NOT NULL DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (id),
    KEY idx_message_attachment_message (message_id),
    KEY idx_message_attachment_file (file_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '站内信消息附件';

CREATE TABLE announcement
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    title      VARCHAR(128)    NOT NULL COMMENT '公告标题',
    content    TEXT            NOT NULL COMMENT '公告正文',
    sender_id  BIGINT UNSIGNED NOT NULL COMMENT '发布管理员',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted    TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_announcement_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '管理员公告';

CREATE TABLE announcement_read
(
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    announcement_id BIGINT UNSIGNED NOT NULL COMMENT '公告 ID',
    user_id         BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
    read_at         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '已读时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_announcement_read (announcement_id, user_id),
    KEY idx_announcement_read_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '公告已读记录';

CREATE TABLE hole_post
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    author_id     BIGINT UNSIGNED NOT NULL COMMENT '真实作者（仅后台可见）',
    anon_alias    VARCHAR(32)     NOT NULL COMMENT '匿名标识，如 匿名同学#4821',
    content       TEXT            NOT NULL COMMENT '帖子正文',
    images        TEXT            NULL COMMENT '图片列表 JSON：[{fileId,url}]',
    like_count    INT             NOT NULL DEFAULT 0 COMMENT '点赞数',
    comment_count INT             NOT NULL DEFAULT 0 COMMENT '已发布评论数',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PUBLISHED' COMMENT 'PUBLISHED / PENDING / HIDDEN',
    sensitive_hit TINYINT         NOT NULL DEFAULT 0 COMMENT '是否命中敏感词',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_hole_post_status (status, created_at),
    KEY idx_hole_post_author (author_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '树洞帖子';

CREATE TABLE hole_comment
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    post_id       BIGINT UNSIGNED NOT NULL COMMENT '帖子 ID',
    author_id     BIGINT UNSIGNED NOT NULL COMMENT '真实作者（仅后台可见）',
    anon_alias    VARCHAR(32)     NOT NULL COMMENT '匿名标识',
    content       VARCHAR(1000)   NOT NULL COMMENT '评论内容',
    parent_id     BIGINT UNSIGNED NULL COMMENT '回复的评论 ID',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PUBLISHED' COMMENT 'PUBLISHED / PENDING / HIDDEN',
    sensitive_hit TINYINT         NOT NULL DEFAULT 0 COMMENT '是否命中敏感词',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_hole_comment_post (post_id, status, created_at),
    KEY idx_hole_comment_author (author_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '树洞评论';

CREATE TABLE hole_like
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    post_id    BIGINT UNSIGNED NOT NULL COMMENT '帖子 ID',
    user_id    BIGINT UNSIGNED NOT NULL COMMENT '点赞用户',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hole_like (post_id, user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '树洞点赞';

ALTER TABLE sys_user
    ADD COLUMN muted_until DATETIME NULL COMMENT '禁言截止时间（为空表示未禁言）' AFTER status;
