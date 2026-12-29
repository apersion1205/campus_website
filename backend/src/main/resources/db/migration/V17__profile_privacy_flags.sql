-- V17: 个人主页隐私开关（是否公开学院/专业、是否公开资料与评论动态）

ALTER TABLE sys_user
    ADD COLUMN show_college_major TINYINT NOT NULL DEFAULT 1 COMMENT '公开主页是否展示学院/专业：1 是 0 否' AFTER signature,
    ADD COLUMN show_activity      TINYINT NOT NULL DEFAULT 1 COMMENT '公开主页是否展示资料与评论动态：1 是 0 否' AFTER show_college_major;
