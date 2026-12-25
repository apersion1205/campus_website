-- V7: 事务日历事项与个人课程表

CREATE TABLE calendar_event
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT UNSIGNED NOT NULL COMMENT '所属用户',
    title       VARCHAR(128)    NOT NULL COMMENT '事项名称',
    event_type  VARCHAR(16)     NOT NULL DEFAULT 'CUSTOM' COMMENT '类型：EXAM 考试 / MAKEUP 补考 / CUSTOM 自定义',
    start_time  DATETIME        NOT NULL COMMENT '开始时间',
    end_time    DATETIME        NOT NULL COMMENT '结束时间',
    location    VARCHAR(128)    NULL COMMENT '地点',
    remark      VARCHAR(255)    NULL COMMENT '备注',
    source      VARCHAR(16)     NOT NULL DEFAULT 'MANUAL' COMMENT '来源：MANUAL 手动 / JW_IMPORT 教务导入',
    jw_event_id VARCHAR(64)     NULL COMMENT '教务系统侧事项 ID（导入去重）',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_calendar_event_user_time (user_id, start_time),
    KEY idx_calendar_event_user_jw (user_id, jw_event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '事务日历事项';

CREATE TABLE course_schedule
(
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id         BIGINT UNSIGNED NOT NULL COMMENT '所属用户',
    name            VARCHAR(128)    NOT NULL COMMENT '课程名',
    teacher         VARCHAR(64)     NULL COMMENT '教师',
    location        VARCHAR(128)    NULL COMMENT '地点',
    weekday         TINYINT         NOT NULL COMMENT '星期：1-7',
    start_section   TINYINT         NOT NULL COMMENT '开始节次',
    end_section     TINYINT         NOT NULL COMMENT '结束节次',
    start_week      TINYINT         NOT NULL DEFAULT 1 COMMENT '起始周',
    end_week        TINYINT         NOT NULL DEFAULT 16 COMMENT '结束周',
    week_type       VARCHAR(8)      NOT NULL DEFAULT 'ALL' COMMENT '单双周：ALL 全部 / ODD 单周 / EVEN 双周',
    credit          DECIMAL(4, 1)   NULL COMMENT '学分',
    assessment_type VARCHAR(16)     NOT NULL DEFAULT 'UNDECIDED' COMMENT '考察形式：EXAM 考试 / ASSESS 考察 / OTHER 其他 / UNDECIDED 未定',
    hours           SMALLINT        NULL COMMENT '课时',
    source          VARCHAR(16)     NOT NULL DEFAULT 'MANUAL' COMMENT '来源：MANUAL 手动 / JW_IMPORT 教务导入',
    jw_course_id    VARCHAR(64)     NULL COMMENT '教务系统侧课程 ID（导入去重）',
    created_at      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_course_schedule_user (user_id, weekday),
    KEY idx_course_schedule_user_jw (user_id, jw_course_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '个人课程表';
