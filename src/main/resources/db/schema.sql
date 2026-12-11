-- MathProbe 数据库结构（H2，MODE=MySQL）
-- 说明：
-- 1. 不使用外键（阿里规范：不得使用外键与级联），关联由应用层保证。
-- 2. 表名、字段名全部小写加下划线。
-- 3. 启动时幂等执行，IF NOT EXISTS 保证可重复运行。
-- 4. 迁移到 MySQL 时仅需把 MERGE 语句改为 INSERT ... ON DUPLICATE KEY UPDATE（见 mapper/ItemMapper.xml）。

CREATE TABLE IF NOT EXISTS item
(
    item_key           VARCHAR(64)  NOT NULL,
    grade              INT          NOT NULL,
    semester           INT          NOT NULL DEFAULT 1,
    kp_code            VARCHAR(64)  NOT NULL,
    type               VARCHAR(16)  NOT NULL,
    level              VARCHAR(16)  NOT NULL,
    stem               VARCHAR(1024) NOT NULL,
    options_json       VARCHAR(2048),
    answer             VARCHAR(256) NOT NULL,
    answer_aliases_json VARCHAR(1024),
    a                  DOUBLE       NOT NULL,
    b                  DOUBLE       NOT NULL,
    c                  DOUBLE       NOT NULL DEFAULT 0,
    explain            VARCHAR(2048),
    source             VARCHAR(16)  NOT NULL,
    family             VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (item_key)
);

CREATE INDEX IF NOT EXISTS idx_item_grade ON item (grade);

CREATE INDEX IF NOT EXISTS idx_item_kp ON item (kp_code);

CREATE TABLE IF NOT EXISTS assessment_session
(
    id             BIGINT AUTO_INCREMENT,
    client_id      VARCHAR(64) NOT NULL,
    nickname       VARCHAR(32),
    mode           VARCHAR(16) NOT NULL,
    start_grade    INT,
    status         VARCHAR(16) NOT NULL,
    theta          DOUBLE      NOT NULL DEFAULT 0,
    se             DOUBLE      NOT NULL DEFAULT 1.25,
    grade_estimate DOUBLE      NOT NULL DEFAULT 0,
    item_count     INT         NOT NULL DEFAULT 0,
    correct_count  INT         NOT NULL DEFAULT 0,
    target_items   INT         NOT NULL DEFAULT 20,
    current_item_key VARCHAR(64),
    started_at     TIMESTAMP   NOT NULL,
    finished_at    TIMESTAMP,
    duration_ms    BIGINT,
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_session_client ON assessment_session (client_id, started_at);

CREATE TABLE IF NOT EXISTS session_answer
(
    id           BIGINT AUTO_INCREMENT,
    session_id   BIGINT       NOT NULL,
    seq          INT          NOT NULL,
    item_key     VARCHAR(64)  NOT NULL,
    item_grade   INT          NOT NULL,
    item_kp      VARCHAR(64)  NOT NULL,
    answer_raw   VARCHAR(256),
    is_correct   BOOLEAN      NOT NULL,
    misconception VARCHAR(32),
    elapsed_ms   INT          NOT NULL DEFAULT 0,
    theta_before DOUBLE       NOT NULL DEFAULT 0,
    theta_after  DOUBLE       NOT NULL DEFAULT 0,
    created_at   TIMESTAMP    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_session_seq UNIQUE (session_id, seq)
);

CREATE INDEX IF NOT EXISTS idx_answer_session ON session_answer (session_id);

CREATE TABLE IF NOT EXISTS item_stat
(
    item_key      VARCHAR(64) NOT NULL,
    exposure      INT         NOT NULL DEFAULT 0,
    correct_count INT         NOT NULL DEFAULT 0,
    total_time_ms BIGINT      NOT NULL DEFAULT 0,
    b_offset      DOUBLE      NOT NULL DEFAULT 0,
    updated_at    TIMESTAMP   NOT NULL,
    PRIMARY KEY (item_key)
);
