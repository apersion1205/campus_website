-- V2: 初始化内置角色

INSERT INTO sys_role (code, name, description, sort_order)
VALUES ('USER', '认证用户', '通过统一身份认证登录的本校学生', 1),
       ('COMPETITION_ADMIN', '竞赛管理员', '可维护竞赛与竞赛类型并审核竞赛申请', 2),
       ('ADMIN', '管理员', '拥有后台全部权限', 3);
