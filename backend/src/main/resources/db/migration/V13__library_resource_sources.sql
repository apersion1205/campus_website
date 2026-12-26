-- V13: 课程资料库开源资源抓取来源、付费/正版资源目录与用户个人授权凭证

ALTER TABLE material
    ADD COLUMN origin      VARCHAR(16)  NOT NULL DEFAULT 'USER' COMMENT 'USER 用户上传 / CRAWLER 开源抓取' AFTER uploader_id,
    ADD COLUMN source_url  VARCHAR(512) NULL COMMENT '外部来源原始链接（抓取去重）' AFTER origin,
    ADD COLUMN source_name VARCHAR(128) NULL COMMENT '外部来源名称（如 GitHub 仓库）' AFTER source_url,
    ADD COLUMN license     VARCHAR(64)  NULL COMMENT '开源许可证（SPDX 标识）' AFTER source_name,
    ADD UNIQUE KEY uk_material_source_url (source_url);

CREATE TABLE resource_source
(
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name         VARCHAR(64)     NOT NULL COMMENT '来源名称',
    source_type  VARCHAR(24)     NOT NULL COMMENT 'GITHUB_REPO / GITHUB_SEARCH / URL',
    target       VARCHAR(512)    NOT NULL COMMENT '仓库 owner/repo、搜索查询或直接 URL',
    license      VARCHAR(64)     NULL COMMENT '来源许可证说明（直接 URL 来源由管理员填写）',
    enabled      TINYINT         NOT NULL DEFAULT 1 COMMENT '是否启用',
    auto_approve TINYINT         NOT NULL DEFAULT 1 COMMENT '抓取入库是否自动发布',
    max_items    INT             NOT NULL DEFAULT 6 COMMENT '单次同步最多导入条数',
    last_sync_at DATETIME        NULL COMMENT '最近同步时间',
    last_result  VARCHAR(1000)   NULL COMMENT '最近同步结果说明',
    created_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_resource_source_target (source_type, target)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '课程资料库开源抓取来源';

CREATE TABLE paid_resource
(
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    name             VARCHAR(128)    NOT NULL COMMENT '资源/软件名称',
    vendor           VARCHAR(128)    NULL COMMENT '厂商/平台',
    description      VARCHAR(1000)   NULL COMMENT '简介与授权说明',
    official_url     VARCHAR(512)    NOT NULL COMMENT '官方页面（购买/下载/登录入口）',
    credential_type  VARCHAR(24)     NOT NULL DEFAULT 'LINK_ONLY' COMMENT 'LINK_ONLY 官方链接 / PERSONAL_TOKEN 官方接口个人令牌',
    verify_url       VARCHAR(512)    NULL COMMENT '官方凭证校验接口（PERSONAL_TOKEN 必填，GET + Authorization: Bearer）',
    requires_account TINYINT         NOT NULL DEFAULT 1 COMMENT '是否需用户本人已购账号',
    sort_order       INT             NOT NULL DEFAULT 0 COMMENT '排序',
    status           VARCHAR(16)     NOT NULL DEFAULT 'APPROVED' COMMENT 'APPROVED / HIDDEN',
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted          TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_paid_resource_status (status, sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '正版/付费软件与资源目录';

CREATE TABLE user_paid_credential
(
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id           BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
    resource_id       BIGINT UNSIGNED NOT NULL COMMENT '付费资源 ID',
    credential_cipher VARCHAR(2048)   NOT NULL COMMENT '个人令牌/授权凭证（AES-GCM 加密，不落明文密码）',
    credential_hint   VARCHAR(16)     NULL COMMENT '凭证末尾提示（仅用于展示）',
    verified          TINYINT         NOT NULL DEFAULT 0 COMMENT '是否已通过官方接口校验',
    verified_at       DATETIME        NULL COMMENT '最近校验时间',
    created_at        DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_paid_credential (user_id, resource_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户个人付费软件授权凭证';

-- 默认开源资料抓取来源：GitHub 开放许可高星计算机学习仓库（MIT / Apache-2.0 / CC-BY / CC-BY-SA）
INSERT INTO resource_source (name, source_type, target, enabled, auto_approve, max_items)
VALUES ('free-programming-books（CC-BY-4.0）', 'GITHUB_REPO', 'EbookFoundation/free-programming-books', 1, 1, 4),
       ('JavaGuide（Apache-2.0）', 'GITHUB_REPO', 'Snailclimb/JavaGuide', 1, 1, 4),
       ('tech-interview-handbook（MIT）', 'GITHUB_REPO', 'yangshun/tech-interview-handbook', 1, 1, 4),
       ('javascript-algorithms（MIT）', 'GITHUB_REPO', 'trekhleb/javascript-algorithms', 1, 1, 4),
       ('TheAlgorithms/Java（MIT）', 'GITHUB_REPO', 'TheAlgorithms/Java', 1, 1, 4),
       ('advanced-java（CC-BY-SA-4.0）', 'GITHUB_REPO', 'doocs/advanced-java', 1, 1, 4),
       ('GitHub 高星计算机课程笔记', 'GITHUB_SEARCH', 'computer science notes in:name,description stars:>500 license:mit', 1, 1, 6);

-- 正版/付费软件目录（默认仅提供官方入口，由用户使用本人账号在官网登录/购买下载）
INSERT INTO paid_resource (name, vendor, description, official_url, credential_type, requires_account, sort_order, status)
VALUES ('JetBrains 学生与教师免费许可证', 'JetBrains', '使用学校邮箱或学籍证明申请 IntelliJ IDEA、PyCharm、WebStorm 等全系列专业版免费教育授权。', 'https://www.jetbrains.com/zh-cn/community/education/#students', 'LINK_ONLY', 1, 1, 'APPROVED'),
       ('GitHub Student Developer Pack', 'GitHub', '学生认证后可免费使用 GitHub Copilot、JetBrains、DigitalOcean 等开发工具与服务。', 'https://education.github.com/pack', 'LINK_ONLY', 1, 2, 'APPROVED'),
       ('Microsoft 365 教育版', 'Microsoft', '使用学校账号登录 Microsoft 365 教育版获取 Word、Excel、PowerPoint 与 OneDrive。', 'https://www.microsoft.com/zh-cn/education/products/office', 'LINK_ONLY', 1, 3, 'APPROVED'),
       ('WPS Office', '金山办公', '前往官网下载 WPS Office，使用本人账号登录后可在多端同步文档。', 'https://www.wps.cn/', 'LINK_ONLY', 0, 4, 'APPROVED'),
       ('Xmind', 'Xmind', '思维导图工具，官网提供免费版与付费 Pro 版，可按需使用本人账号购买下载。', 'https://xmind.cn/', 'LINK_ONLY', 0, 5, 'APPROVED');

INSERT INTO sys_permission (code, name, remark)
VALUES ('resource-source:manage', '开源资料抓取管理', '配置开源资料抓取来源并手动触发同步'),
       ('paid-resource:manage', '正版资源管理', '维护正版/付费软件资源目录');

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
         JOIN sys_permission p ON p.code IN ('resource-source:manage', 'paid-resource:manage')
WHERE r.code = 'ADMIN';
