-- V4: 用户表补充学院与专业字段（来自统一身份认证返回信息）

ALTER TABLE sys_user
    ADD COLUMN college VARCHAR(64) NULL COMMENT '学院' AFTER real_name,
    ADD COLUMN major   VARCHAR(64) NULL COMMENT '专业' AFTER college;
