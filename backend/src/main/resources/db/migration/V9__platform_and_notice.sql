-- V9: 学习平台与通知公告

CREATE TABLE learning_platform
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name          VARCHAR(64)     NOT NULL COMMENT '平台名称',
    description   VARCHAR(500)    NULL COMMENT '简介',
    url           VARCHAR(512)    NOT NULL COMMENT '访问链接',
    icon_url      VARCHAR(512)    NULL COMMENT '图标地址',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED / HIDDEN',
    submitted_by  BIGINT UNSIGNED NULL COMMENT '提交人',
    reviewer_id   BIGINT UNSIGNED NULL COMMENT '审核人',
    sort_order    INT             NOT NULL DEFAULT 0 COMMENT '排序',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_learning_platform_status (status, sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '学习平台';

CREATE TABLE notice_source
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name          VARCHAR(64)     NOT NULL COMMENT '来源名称',
    category      VARCHAR(16)     NOT NULL DEFAULT 'OTHER' COMMENT 'SCHOOL 全校 / COLLEGE 学院 / JWC 教务处 / OTHER 其他',
    list_url      VARCHAR(512)    NOT NULL COMMENT '列表页地址',
    enabled       TINYINT         NOT NULL DEFAULT 1 COMMENT '是否启用',
    crawl_config  TEXT            NULL COMMENT '抓取规则 JSON（预留：选择器/前缀等）',
    last_crawl_at DATETIME        NULL COMMENT '最近抓取时间',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notice_source_list_url (list_url)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '通知公告抓取来源';

CREATE TABLE notice
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    source_id     BIGINT UNSIGNED NULL COMMENT '来源（手动发布为空）',
    category      VARCHAR(16)     NOT NULL DEFAULT 'OTHER' COMMENT 'SCHOOL / COLLEGE / JWC / OTHER',
    title         VARCHAR(255)    NOT NULL COMMENT '标题',
    publish_time  DATE            NULL COMMENT '发布日期',
    original_url  VARCHAR(512)    NULL COMMENT '原始链接（爬取去重）',
    content_html  MEDIUMTEXT      NULL COMMENT '正文 HTML（已净化）',
    attachments   TEXT            NULL COMMENT '附件列表 JSON：[{name,url}]',
    origin        VARCHAR(16)     NOT NULL DEFAULT 'CRAWLED' COMMENT 'CRAWLED 爬取 / MANUAL 手动发布',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待审核 / PUBLISHED 已发布 / HIDDEN 已隐藏 / IGNORED 已忽略',
    reviewer_id   BIGINT UNSIGNED NULL COMMENT '审核人',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_notice_original_url (original_url),
    KEY idx_notice_status_time (status, publish_time),
    KEY idx_notice_category (category, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '通知公告';

INSERT INTO learning_platform (name, description, url, status, sort_order)
VALUES ('洛谷', '算法与数据结构在线题库、题解与竞赛', 'https://www.luogu.com.cn/', 'APPROVED', 1),
       ('LeetCode', '经典算法题库与周赛', 'https://leetcode.cn/', 'APPROVED', 2),
       ('中国大学 MOOC', '高校课程在线学习平台', 'https://www.icourse163.org/', 'APPROVED', 3),
       ('MDN Web Docs', 'Web 前端技术权威文档', 'https://developer.mozilla.org/zh-CN/', 'APPROVED', 4),
       ('菜鸟教程', '编程语言与工具入门教程', 'https://www.runoob.com/', 'APPROVED', 5);

INSERT INTO notice_source (name, category, list_url)
VALUES ('教务处', 'JWC', 'https://jiaowu.hebeu.edu.cn/jxgg.htm'),
       ('河北工程大学官网', 'SCHOOL', 'https://www.hebeu.edu.cn/');
