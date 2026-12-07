-- 伴生式知识中枢 v0.3 — 纯建表 SQL（不含 CREATE DATABASE）
-- 适用于 Spring Boot sql.init 自动加载
-- 前提：数据库 oh_knowledge_hub 已手动创建

-- 0. 用户
CREATE TABLE IF NOT EXISTS t_user (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    username      VARCHAR(64) UNIQUE NOT NULL,
    password_hash VARCHAR(256) NOT NULL,
    role          VARCHAR(32) NOT NULL DEFAULT 'USER',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. AI 对话会话
CREATE TABLE IF NOT EXISTS t_ai_session (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id        BIGINT NOT NULL,
    mode           ENUM('GENERAL','PROJECT_COMPANION') DEFAULT 'GENERAL',
    project_id     BIGINT,
    title          VARCHAR(200) DEFAULT '新对话',
    total_tokens   BIGINT DEFAULT 0,
    status         VARCHAR(20) DEFAULT 'ACTIVE',
    last_active_at DATETIME,
    turn_count    INT DEFAULT 0 COMMENT '轮次计数',
    created_at     DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user (user_id),
    INDEX idx_status_active (status, last_active_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4. AI 对话消息
CREATE TABLE IF NOT EXISTS t_ai_message (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id  BIGINT NOT NULL,
    role        VARCHAR(20) NOT NULL,
    content     MEDIUMTEXT NOT NULL,
    image_urls  TEXT,
    token_count INT DEFAULT 0,
    project_id  BIGINT,
    seq         INT NOT NULL,
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_session_seq (session_id, seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 6. 个人知识文档
CREATE TABLE IF NOT EXISTS t_kb_personal_doc (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id           BIGINT NOT NULL,
    title             VARCHAR(300) NOT NULL,
    content_md        MEDIUMTEXT,
    summary           VARCHAR(500),
    tags              VARCHAR(500),
    category          VARCHAR(100),
    vector_id         VARCHAR(200),
    minio_path        VARCHAR(500),
    status            VARCHAR(20) DEFAULT 'PUBLISHED',
    source_session_id BIGINT,
    source_message_id BIGINT,
    created_at        DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted           TINYINT DEFAULT 0,
    INDEX idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 7. 小组知识文档
CREATE TABLE IF NOT EXISTS t_kb_org_doc (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    org_id        BIGINT NOT NULL,
    title         VARCHAR(300) NOT NULL,
    content_md    MEDIUMTEXT,
    summary       VARCHAR(500),
    tags          VARCHAR(500),
    proposer_id   BIGINT NOT NULL,
    reviewer_id   BIGINT,
    review_status ENUM('PENDING','USER_APPROVED','APPROVED','REJECTED') DEFAULT 'PENDING',
    vector_id     VARCHAR(200),
    minio_path    VARCHAR(500),
    faq_priority  TINYINT DEFAULT 1,
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT DEFAULT 0,
    INDEX idx_org (org_id),
    INDEX idx_status (review_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 16. 系统迭代日志
CREATE TABLE IF NOT EXISTS t_system_changelog (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    type           VARCHAR(32) NOT NULL COMMENT 'fix / feat / refactor / deploy',
    title          VARCHAR(200) NOT NULL,
    description    TEXT,
    files_changed  TEXT COMMENT '改动的文件列表',
    commit_hash    VARCHAR(64),
    deployed_at    DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 17. LLM 配置持久化
CREATE TABLE IF NOT EXISTS t_llm_config (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id           BIGINT NOT NULL,
    provider          VARCHAR(32) NOT NULL DEFAULT 'deepseek',
    api_key_encrypted VARCHAR(512) NOT NULL,
    base_url          VARCHAR(256),
    model             VARCHAR(128),
    updated_at        DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 18. pipeline 执行轨迹
CREATE TABLE IF NOT EXISTS t_pipeline_trace (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    pipeline_type       VARCHAR(32)  NOT NULL COMMENT 'pipeline 类型: knowledge/insight/skill/noise',
    trigger_source      VARCHAR(100) NOT NULL COMMENT '触发来源, 格式 session:{id}',
    trigger_user_id     BIGINT       DEFAULT NULL COMMENT '触发用户 ID',
    status              VARCHAR(16)  DEFAULT 'running' COMMENT '执行状态: running/completed/failed',
    steps               JSON         NOT NULL COMMENT '步骤明细JSON: [{name,status,summary,durationMs,model}]',
    total_duration_ms   INT          DEFAULT 0 COMMENT '总耗时(毫秒)',
    total_tokens        INT          DEFAULT 0 COMMENT '总token消耗',
    error_message       VARCHAR(1000) DEFAULT NULL COMMENT '错误信息',
    created_at          DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    completed_at        DATETIME     DEFAULT NULL COMMENT '完成时间',
    INDEX idx_trigger (trigger_source) COMMENT '按触发来源查询加速',
    INDEX idx_status (status, created_at) COMMENT '按状态+时间查询加速'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='pipeline执行轨迹';

-- 19. 知识图谱边
CREATE TABLE IF NOT EXISTS t_kb_doc_edge (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    src_doc_id      BIGINT NOT NULL COMMENT '源文档 ID',
    dst_doc_id      BIGINT NOT NULL COMMENT '目标文档 ID',
    relation        ENUM('references','contradicts','supersedes',
                         'part_of','related_to','source_of',
                         'validates','discussed_in') NOT NULL COMMENT '关系类型',
    source          ENUM('wikilink','manual','auto_detect') NOT NULL COMMENT '边来源',
    created_by      BIGINT DEFAULT NULL COMMENT '创建者（手动关联时记录）',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_src (src_doc_id) COMMENT '按源文档查',
    INDEX idx_dst (dst_doc_id) COMMENT '按目标文档查',
    UNIQUE KEY uk_edge (src_doc_id, dst_doc_id, relation) COMMENT '防止重复边'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识图谱边';

-- 21. 跨会话记忆 — 原子事实
CREATE TABLE IF NOT EXISTS t_memory_fact (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id         BIGINT NOT NULL,
    fact            VARCHAR(500) NOT NULL COMMENT '原子事实',
    tags            VARCHAR(300) COMMENT '逗号分隔的标签',
    source_session  BIGINT COMMENT '来源会话 ID',
    pinned          TINYINT DEFAULT 0 COMMENT '置顶标记，1=始终返回',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user (user_id),
    INDEX idx_user_pinned (user_id, pinned)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='跨会话记忆事实表';

-- 22. 会话摘要快照
CREATE TABLE IF NOT EXISTS t_session_snapshot (
    session_id      BIGINT PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    last_summary    TEXT COMMENT '上次编译时的摘要快照',
    updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_snap_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会话摘要快照表';

-- 23. 个人数仓：文档元数据与评估表
CREATE TABLE IF NOT EXISTS t_doc_meta (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    doc_id          BIGINT       NOT NULL COMMENT '关联文档ID（自由区或知识库）',
    stage           VARCHAR(20)  NOT NULL DEFAULT 'ODS' COMMENT 'ODS/EVALUATING/ADMITTED/DORMANT',
    meta_json       JSON         NULL     COMMENT '元数据（受控词表字段）',
    score_total     DECIMAL(4,3) NULL     COMMENT '当前总分 0~1',
    score_breakdown JSON         NULL     COMMENT '各维度分 {relevance,novelty,actionability,trust,timeliness}',
    confidence      DECIMAL(4,3) NULL     COMMENT '字段级置信度汇总',
    signal_weights  JSON         NULL     COMMENT '信号源权重快照 {rule,source,vector,llm}',
    score_origin    VARCHAR(20)  NULL     COMMENT 'computed/manual/manual_reverted',
    manual_score    DECIMAL(4,3) NULL     COMMENT '手动修改后的分数（用户覆盖判断）',
    ideal_score     DECIMAL(4,3) NULL     COMMENT '理想分数（算法监督信号）',
    ideal_notes     VARCHAR(255) NULL     COMMENT '理想分数备注（可选）',
    ideal_at        DATETIME     NULL     COMMENT '理想分数填写时间',
    feedback_count  INT          NOT NULL DEFAULT 0 COMMENT '反馈标注次数',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_doc_id (doc_id),
    INDEX idx_stage (stage),
    INDEX idx_score (score_total)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人数仓：文档元数据与评估';

-- 24. 个人数仓：分数反馈历史（修改轨迹）
CREATE TABLE IF NOT EXISTS t_score_feedback (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    doc_id      BIGINT       NOT NULL COMMENT '文档ID',
    field       VARCHAR(20)  NOT NULL COMMENT 'dimension/total/ideal',
    dimension   VARCHAR(20)  NULL     COMMENT 'field=dimension 时记录维度名',
    old_value   DECIMAL(4,3) NULL     COMMENT '旧值',
    new_value   DECIMAL(4,3) NOT NULL COMMENT '新值',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_doc (doc_id),
    INDEX idx_field (field)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人数仓：分数反馈历史';

-- 25. 个人数仓：维度权重版本
CREATE TABLE IF NOT EXISTS t_score_weight (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    version    INT          NOT NULL COMMENT '版本号',
    weights    JSON         NOT NULL COMMENT '{relevance,novelty,actionability,trust,timeliness}',
    sample_cnt INT          NOT NULL COMMENT '拟合所用样本数',
    mse        DECIMAL(6,5) NULL     COMMENT '拟合均方误差',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    active     TINYINT      NOT NULL DEFAULT 0 COMMENT '当前生效版本',
    UNIQUE KEY uk_version (version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人数仓：维度权重版本';

-- 健康每日数据（Intervals.icu 同步 + 日记提取）
CREATE TABLE IF NOT EXISTS t_health_daily (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    date        DATE NOT NULL,
    user_id     BIGINT NOT NULL DEFAULT 1,

    -- 身体数据（Intervals.icu）
    resting_hr      INT         COMMENT '静息心率 bpm',
    sleep_secs      INT         COMMENT '睡眠时长 秒',
    sleep_score     DECIMAL(5,2) COMMENT '华为睡眠评分 0-100',
    sleep_quality   INT         COMMENT '华为睡眠质量 1-4',
    steps           INT         COMMENT '每日步数',

    -- 主观数据（日记 LLM 提取）
    pressure        INT         COMMENT '主观压力 1-5',
    emotion         VARCHAR(50) COMMENT '核心情绪标签',
    attribution     TEXT        COMMENT '压力/情绪归因',

    -- 待办
    planned_tasks   TEXT        COMMENT '今日待办，换行分隔',

    -- 系统字段
    card_generated  TINYINT DEFAULT 0 COMMENT '每日卡片是否已生成',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    UNIQUE KEY uk_date_user (date, user_id),
    INDEX idx_date (date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='健康每日数据';
