-- V14: 个人资料（QQ、个性签名）与课程教材照

ALTER TABLE sys_user
    ADD COLUMN qq        VARCHAR(32)  NULL COMMENT 'QQ 号' AFTER avatar_url,
    ADD COLUMN signature VARCHAR(255) NULL COMMENT '个性签名' AFTER qq;

ALTER TABLE course
    ADD COLUMN textbook_images TEXT NULL COMMENT '教材照列表（JSON 数组：[{"fileId":1,"name":"教材名"}]）' AFTER description;
