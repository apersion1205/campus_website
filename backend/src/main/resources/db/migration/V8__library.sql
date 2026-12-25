-- V8: 课程资料库（课程、资料、附件、评分、评论、敏感词、反馈）

CREATE TABLE course
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name        VARCHAR(128)    NOT NULL COMMENT '课程名称',
    teacher     VARCHAR(64)     NULL COMMENT '授课教师',
    year        SMALLINT        NOT NULL COMMENT '开课年份',
    description VARCHAR(1000)   NULL COMMENT '课程简介',
    status      VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / HIDDEN',
    created_by  BIGINT UNSIGNED NULL COMMENT '创建人',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_course_name (name),
    KEY idx_course_teacher (teacher),
    KEY idx_course_year (year)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '课程';

CREATE TABLE file_object
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    object_key    VARCHAR(255)    NOT NULL COMMENT '对象存储 key',
    original_name VARCHAR(255)    NOT NULL COMMENT '原始文件名',
    size          BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '字节数',
    mime          VARCHAR(128)    NULL COMMENT 'MIME 类型',
    sha256        CHAR(64)        NULL COMMENT '内容摘要',
    uploader_id   BIGINT UNSIGNED NULL COMMENT '上传人',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_object_key (object_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '文件对象（MinIO）';

CREATE TABLE material
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    title         VARCHAR(128)    NOT NULL COMMENT '资料标题',
    content_md    MEDIUMTEXT      NULL COMMENT 'Markdown 正文',
    category      VARCHAR(16)     NOT NULL DEFAULT 'COURSE' COMMENT 'COURSE 课程资料 / RESOURCE 资源分享',
    course_id     BIGINT UNSIGNED NULL COMMENT '所属课程（资源分享为空）',
    uploader_id   BIGINT UNSIGNED NOT NULL COMMENT '上传人',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED / HIDDEN',
    review_remark VARCHAR(255)    NULL COMMENT '审核意见',
    reviewer_id   BIGINT UNSIGNED NULL COMMENT '审核人',
    rating_avg    DECIMAL(3, 2)   NOT NULL DEFAULT 0 COMMENT '评分均值',
    rating_count  INT             NOT NULL DEFAULT 0 COMMENT '评分人数',
    comment_count INT             NOT NULL DEFAULT 0 COMMENT '已通过评论数',
    view_count    INT             NOT NULL DEFAULT 0 COMMENT '浏览次数',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_material_course (course_id, status, updated_at),
    KEY idx_material_category (category, status, updated_at),
    KEY idx_material_uploader (uploader_id, status),
    FULLTEXT KEY ft_material_title_content (title, content_md) WITH PARSER ngram
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料（课程资料与资源分享共用）';

CREATE TABLE material_attachment
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_id BIGINT UNSIGNED NOT NULL COMMENT '资料 ID',
    file_id     BIGINT UNSIGNED NOT NULL COMMENT '文件 ID',
    sort_order  INT             NOT NULL DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (id),
    KEY idx_material_attachment_material (material_id),
    KEY idx_material_attachment_file (file_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料附件';

CREATE TABLE material_rating
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_id BIGINT UNSIGNED NOT NULL COMMENT '资料 ID',
    user_id     BIGINT UNSIGNED NOT NULL COMMENT '评分用户',
    score       TINYINT         NOT NULL COMMENT '评分 1-5',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_material_rating (material_id, user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料评分';

CREATE TABLE material_comment
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_id   BIGINT UNSIGNED NOT NULL COMMENT '资料 ID',
    user_id       BIGINT UNSIGNED NOT NULL COMMENT '评论用户',
    parent_id     BIGINT UNSIGNED NULL COMMENT '回复的评论 ID',
    content       VARCHAR(1000)   NOT NULL COMMENT '评论内容',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED / HIDDEN',
    sensitive_hit TINYINT         NOT NULL DEFAULT 0 COMMENT '是否命中敏感词',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_material_comment_material (material_id, status),
    KEY idx_material_comment_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资料评论';

CREATE TABLE sensitive_word
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    word       VARCHAR(64)     NOT NULL COMMENT '敏感词',
    category   VARCHAR(32)     NULL COMMENT '分类',
    enabled    TINYINT         NOT NULL DEFAULT 1 COMMENT '是否启用',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sensitive_word_word (word)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '敏感词库';

CREATE TABLE feedback
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT UNSIGNED NULL COMMENT '提交用户（游客可空）',
    type        VARCHAR(16)     NOT NULL DEFAULT 'OTHER' COMMENT 'BUG / SUGGESTION / REPORT / OTHER',
    title       VARCHAR(128)    NOT NULL COMMENT '标题',
    content     TEXT            NOT NULL COMMENT '详细描述',
    target_type VARCHAR(32)     NULL COMMENT '举报对象类型：MATERIAL / COMMENT / POST / PLATFORM',
    target_id   BIGINT UNSIGNED NULL COMMENT '举报对象 ID',
    contact     VARCHAR(64)     NULL COMMENT '联系方式（游客）',
    status      VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PROCESSING / RESOLVED / REJECTED / CLOSED',
    admin_reply TEXT            NULL COMMENT '处理结果/回复',
    handler_id  BIGINT UNSIGNED NULL COMMENT '处理人',
    handled_at  DATETIME        NULL COMMENT '处理时间',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_feedback_status (status, type),
    KEY idx_feedback_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '反馈与举报';

INSERT INTO sensitive_word (word, category)
VALUES ('加微信', '引流'), ('刷单', '违规'), ('代考', '违规'), ('代写', '违规'), ('赌博', '违法'), ('色情', '违法');

INSERT INTO course (name, teacher, year, description)
VALUES ('数据结构', '王老师', 2026, '线性表、树、图、查找与排序等数据结构与算法基础'),
       ('操作系统', '李老师', 2026, '进程管理、内存管理、文件系统与设备管理');
