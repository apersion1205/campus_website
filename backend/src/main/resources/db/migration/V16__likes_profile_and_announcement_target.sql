-- V16: 资料/评论点赞、评论点赞数，以及公告定向发布（学院/专业）与重要公告标记

ALTER TABLE material
    ADD COLUMN like_count INT NOT NULL DEFAULT 0 COMMENT '资料点赞数' AFTER view_count;

ALTER TABLE material_comment
    ADD COLUMN like_count INT NOT NULL DEFAULT 0 COMMENT '评论点赞数' AFTER sensitive_hit;

CREATE TABLE material_like
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_id BIGINT UNSIGNED NOT NULL COMMENT '资料 ID',
    user_id     BIGINT UNSIGNED NOT NULL COMMENT '点赞用户',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_material_like (material_id, user_id),
    KEY idx_material_like_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料点赞';

CREATE TABLE material_comment_like
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    comment_id BIGINT UNSIGNED NOT NULL COMMENT '评论 ID',
    user_id    BIGINT UNSIGNED NOT NULL COMMENT '点赞用户',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_material_comment_like (comment_id, user_id),
    KEY idx_material_comment_like_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料评论点赞';

ALTER TABLE announcement
    ADD COLUMN target_college VARCHAR(64) NULL COMMENT '目标学院（空=不限）' AFTER content,
    ADD COLUMN target_major   VARCHAR(64) NULL COMMENT '目标专业（空=不限）' AFTER target_college,
    ADD COLUMN important      TINYINT     NOT NULL DEFAULT 0 COMMENT '是否重要公告（未读时登录后强制弹窗）' AFTER target_major;
