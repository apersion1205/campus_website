-- V5: 主页服务入口与校历（假期/调休）

CREATE TABLE service_link
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name        VARCHAR(64)     NOT NULL COMMENT '服务名称',
    description VARCHAR(255)    NULL COMMENT '简要描述',
    url         VARCHAR(512)    NOT NULL COMMENT '跳转地址（仅 http/https）',
    icon_url    VARCHAR(512)    NULL COMMENT '图标地址',
    category    VARCHAR(16)     NOT NULL DEFAULT 'CAMPUS' COMMENT '分类：CAMPUS 校园服务 / TOOL 实用工具 / DEV 开发工具',
    sort_order  INT             NOT NULL DEFAULT 0 COMMENT '排序（升序）',
    enabled     TINYINT         NOT NULL DEFAULT 1 COMMENT '是否启用：1 是 0 否',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_service_link_category (category, sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '主页常用服务入口';

CREATE TABLE school_calendar
(
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    date       DATE            NOT NULL COMMENT '日期',
    day_type   VARCHAR(16)     NOT NULL COMMENT '类型：HOLIDAY 假期 / WORKDAY 调休工作日',
    name       VARCHAR(64)     NULL COMMENT '假期名称，如 元旦、寒假',
    remark     VARCHAR(255)    NULL COMMENT '备注',
    created_by BIGINT UNSIGNED NULL COMMENT '维护人',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_school_calendar_date (date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '校历（假期与调休工作日）';

-- 初始化常用服务入口（管理员可在后台增删改）
INSERT INTO service_link (name, description, url, category, sort_order)
VALUES ('教务系统', '教学管理信息服务平台（正方 V9）', 'https://jwglxxfwpt.hebeu.edu.cn/xtgl/login_slogin.html', 'CAMPUS', 1),
       ('教务处', '教务处通知与教学管理规定', 'https://jiaowu.hebeu.edu.cn/', 'CAMPUS', 2),
       ('融合门户', '河北工程大学融合门户', 'https://portal.hebeu.edu.cn/', 'CAMPUS', 3),
       ('一网通办', '校园事务线上办理', 'https://bsdt.hebeu.edu.cn/', 'CAMPUS', 4),
       ('DeepSeek', 'AI 助手', 'https://chat.deepseek.com/', 'TOOL', 10),
       ('Gitee', '国内代码托管平台', 'https://gitee.com/', 'DEV', 20),
       ('GitHub', '代码托管与开源社区', 'https://github.com/', 'DEV', 21),
       ('CodeServer', '在线 VSCode 开发环境入口', 'https://github.com/coder/code-server', 'DEV', 22);
