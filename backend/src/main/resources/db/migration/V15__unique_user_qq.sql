-- V15: QQ 号全站唯一（用于凭 QQ 号登录；NULL 不参与唯一约束）

ALTER TABLE sys_user
    ADD UNIQUE KEY uk_sys_user_qq (qq);
