-- V6: 竞赛类型、竞赛、竞赛申请

CREATE TABLE competition_type
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name       VARCHAR(32)     NOT NULL COMMENT '类型名称（固定集合，管理员可维护）',
    color      VARCHAR(16)     NULL COMMENT '展示颜色，如 #1f5eff',
    sort_order INT             NOT NULL DEFAULT 0 COMMENT '排序',
    enabled    TINYINT         NOT NULL DEFAULT 1 COMMENT '是否启用：1 是 0 否',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_competition_type_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '竞赛类型';

CREATE TABLE competition
(
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    title        VARCHAR(128)    NOT NULL COMMENT '竞赛名称',
    type_id      BIGINT UNSIGNED NOT NULL COMMENT '竞赛类型',
    description  TEXT            NULL COMMENT '简介',
    start_time   DATETIME        NOT NULL COMMENT '开始时间',
    end_time     DATETIME        NOT NULL COMMENT '结束时间',
    location     VARCHAR(128)    NULL COMMENT '地点（线上可填线上）',
    register_url VARCHAR(512)    NULL COMMENT '报名链接',
    source       VARCHAR(16)     NOT NULL DEFAULT 'ADMIN' COMMENT '来源：ADMIN 管理员直接发布 / USER 用户申请通过',
    submitter_id BIGINT UNSIGNED NULL COMMENT '提交人（用户申请时）',
    status       VARCHAR(16)     NOT NULL DEFAULT 'PUBLISHED' COMMENT '状态：PUBLISHED 已发布 / HIDDEN 已下架',
    created_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted      TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_competition_time (start_time, end_time),
    KEY idx_competition_type (type_id),
    KEY idx_competition_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '竞赛';

CREATE TABLE competition_application
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    title         VARCHAR(128)    NOT NULL COMMENT '竞赛名称',
    type_id       BIGINT UNSIGNED NOT NULL COMMENT '竞赛类型',
    description   TEXT            NULL COMMENT '简介',
    start_time    DATETIME        NOT NULL COMMENT '开始时间',
    end_time      DATETIME        NOT NULL COMMENT '结束时间',
    location      VARCHAR(128)    NULL COMMENT '地点',
    register_url  VARCHAR(512)    NULL COMMENT '报名链接',
    applicant_id  BIGINT UNSIGNED NOT NULL COMMENT '申请人',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / APPROVED / REJECTED',
    review_remark VARCHAR(255)    NULL COMMENT '审核意见',
    reviewer_id   BIGINT UNSIGNED NULL COMMENT '审核人',
    reviewed_at   DATETIME        NULL COMMENT '审核时间',
    competition_id BIGINT UNSIGNED NULL COMMENT '通过后生成的竞赛 ID',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_competition_application_status (status),
    KEY idx_competition_application_applicant (applicant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '竞赛申请';

INSERT INTO competition_type (name, color, sort_order)
VALUES ('数学建模', '#2563eb', 1),
       ('程序设计', '#16a34a', 2),
       ('电子设计', '#f59e0b', 3),
       ('智能车与机器人', '#7c3aed', 4),
       ('创新创业', '#dc2626', 5),
       ('其他', '#64748b', 6);
