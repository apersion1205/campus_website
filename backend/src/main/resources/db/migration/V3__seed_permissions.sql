-- V3: 初始化后台权限码与角色-权限映射

INSERT INTO sys_permission (code, name, remark)
VALUES ('dashboard:view', '查看仪表盘', '后台首页统计数据'),
       ('user:manage', '用户管理', '启停用户、分配角色'),
       ('service:manage', '服务入口管理', '维护主页常用服务聚合入口'),
       ('calendar:holiday:manage', '校历管理', '维护假期与调休安排'),
       ('competition:manage', '竞赛管理', '直接发布/编辑竞赛与维护竞赛类型'),
       ('competition:review', '竞赛申请审核', '审核用户提交的竞赛申请'),
       ('course:manage', '课程管理', '新增/编辑课程'),
       ('material:review', '资料审核', '审核、上下架课程资料与资源分享'),
       ('comment:review', '评论审核', '审核、隐藏评论'),
       ('platform:review', '学习平台审核', '审核学习平台申请'),
       ('notice:manage', '通知公告管理', '审核爬取的通知、手动发布公告'),
       ('notice:source:manage', '通知来源管理', '配置爬虫来源与抓取规则'),
       ('announcement:publish', '公告群发', '站内信公告推送'),
       ('hole:moderate', '树洞管理', '隐藏或删除树洞帖子与评论'),
       ('feedback:handle', '反馈处理', '处理用户反馈与举报'),
       ('sensitive-word:manage', '敏感词管理', '维护敏感词库'),
       ('operation-log:view', '操作日志查看', '查看后台操作日志');

-- ADMIN 拥有全部权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
         CROSS JOIN sys_permission p
WHERE r.code = 'ADMIN';

-- 竞赛管理员：仪表盘 + 竞赛管理与审核
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
         JOIN sys_permission p ON p.code IN ('dashboard:view', 'competition:manage', 'competition:review')
WHERE r.code = 'COMPETITION_ADMIN';
