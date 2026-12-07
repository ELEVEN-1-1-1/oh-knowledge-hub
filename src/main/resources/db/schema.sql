-- =============================================================
-- 伴生式知识中枢 v0.3 — SQL Server 版建表脚本（幂等）
-- 注意：不使用 IF...BEGIN...END 块（Spring ScriptUtils 不支持块拆分），
--       全部采用单语句 IF 形式，保证每条语句可独立执行
-- 前提：数据库 oh_knowledge_hub 已手动创建
-- =============================================================

-- 0. 用户
IF OBJECT_ID(N'dbo.t_user', N'U') IS NULL
    CREATE TABLE dbo.t_user (
        id            BIGINT IDENTITY(1,1) PRIMARY KEY,
        username      NVARCHAR(64) NOT NULL,
        password_hash NVARCHAR(256) NOT NULL,
        role          NVARCHAR(32) NOT NULL DEFAULT 'USER',
        created_at    DATETIME2 NOT NULL DEFAULT (GETDATE()),
        CONSTRAINT uk_t_user_username UNIQUE (username)
    );

-- 3. AI 对话会话
IF OBJECT_ID(N'dbo.t_ai_session', N'U') IS NULL
    CREATE TABLE dbo.t_ai_session (
        id             BIGINT IDENTITY(1,1) PRIMARY KEY,
        user_id        BIGINT NOT NULL,
        mode           NVARCHAR(32) NOT NULL DEFAULT 'GENERAL',
        project_id     BIGINT NULL,
        title          NVARCHAR(200) NOT NULL DEFAULT '新对话',
        total_tokens   BIGINT NOT NULL DEFAULT 0,
        status         NVARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
        last_active_at DATETIME2 NULL,
        turn_count     INT NOT NULL DEFAULT 0,
        summary        NVARCHAR(MAX) NULL,
        pinned         TINYINT NOT NULL DEFAULT 0,
        curated        TINYINT NOT NULL DEFAULT 0,
        created_at     DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at     DATETIME2 NULL
    );

-- 4. AI 对话消息
IF OBJECT_ID(N'dbo.t_ai_message', N'U') IS NULL
    CREATE TABLE dbo.t_ai_message (
        id          BIGINT IDENTITY(1,1) PRIMARY KEY,
        session_id  BIGINT NOT NULL,
        role        NVARCHAR(20) NOT NULL,
        content     NVARCHAR(MAX) NOT NULL,
        image_urls  NVARCHAR(MAX) NULL,
        token_count INT NOT NULL DEFAULT 0,
        project_id  BIGINT NULL,
        seq         INT NOT NULL,
        created_at  DATETIME2 NOT NULL DEFAULT (GETDATE())
    );

-- 6. 个人知识文档
IF OBJECT_ID(N'dbo.t_kb_personal_doc', N'U') IS NULL
    CREATE TABLE dbo.t_kb_personal_doc (
        id                BIGINT IDENTITY(1,1) PRIMARY KEY,
        user_id           BIGINT NOT NULL,
        title             NVARCHAR(300) NOT NULL,
        content_md        NVARCHAR(MAX) NULL,
        summary           NVARCHAR(500) NULL,
        tags              NVARCHAR(500) NULL,
        category          NVARCHAR(100) NULL,
        vector_id         NVARCHAR(200) NULL,
        minio_path        NVARCHAR(500) NULL,
        status            NVARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
        source_session_id BIGINT NULL,
        source_message_id BIGINT NULL,
        created_at        DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at        DATETIME2 NULL,
        deleted           TINYINT NOT NULL DEFAULT 0
    );

-- 7. 小组知识文档
IF OBJECT_ID(N'dbo.t_kb_org_doc', N'U') IS NULL
    CREATE TABLE dbo.t_kb_org_doc (
        id            BIGINT IDENTITY(1,1) PRIMARY KEY,
        org_id        BIGINT NOT NULL,
        title         NVARCHAR(300) NOT NULL,
        content_md    NVARCHAR(MAX) NULL,
        summary       NVARCHAR(500) NULL,
        tags          NVARCHAR(500) NULL,
        proposer_id   BIGINT NOT NULL,
        reviewer_id   BIGINT NULL,
        review_status NVARCHAR(32) NOT NULL DEFAULT 'PENDING',
        vector_id     NVARCHAR(200) NULL,
        minio_path    NVARCHAR(500) NULL,
        faq_priority  TINYINT NOT NULL DEFAULT 1,
        created_at    DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at    DATETIME2 NULL,
        deleted       TINYINT NOT NULL DEFAULT 0
    );

-- 16. 系统迭代日志
IF OBJECT_ID(N'dbo.t_system_changelog', N'U') IS NULL
    CREATE TABLE dbo.t_system_changelog (
        id            BIGINT IDENTITY(1,1) PRIMARY KEY,
        type          NVARCHAR(32) NOT NULL,
        title         NVARCHAR(200) NOT NULL,
        description   NVARCHAR(MAX) NULL,
        files_changed NVARCHAR(MAX) NULL,
        commit_hash   NVARCHAR(64) NULL,
        deployed_at   DATETIME2 NOT NULL DEFAULT (GETDATE())
    );

-- 17. LLM 配置持久化
IF OBJECT_ID(N'dbo.t_llm_config', N'U') IS NULL
    CREATE TABLE dbo.t_llm_config (
        id                        BIGINT IDENTITY(1,1) PRIMARY KEY,
        user_id                   BIGINT NOT NULL,
        provider                  NVARCHAR(32) NOT NULL DEFAULT 'deepseek',
        api_type                  NVARCHAR(20) NULL,
        api_key_encrypted         NVARCHAR(512) NOT NULL,
        base_url                  NVARCHAR(256) NULL,
        chat_model                NVARCHAR(128) NULL,
        light_model               NVARCHAR(128) NULL,
        heavy_model               NVARCHAR(128) NULL,
        vision_model              NVARCHAR(128) NULL,
        vision_enabled            TINYINT NOT NULL DEFAULT 0,
        vision_api_key_encrypted  NVARCHAR(512) NULL,
        vision_base_url           NVARCHAR(256) NULL,
        image_gen_model           NVARCHAR(128) NULL,
        image_gen_enabled         TINYINT NOT NULL DEFAULT 0,
        voice_model               NVARCHAR(128) NULL,
        voice_enabled             TINYINT NOT NULL DEFAULT 0,
        video_model               NVARCHAR(128) NULL,
        video_enabled             TINYINT NOT NULL DEFAULT 0,
        updated_at                DATETIME2 NULL,
        CONSTRAINT uk_t_llm_config_user UNIQUE (user_id)
    );

-- 18. pipeline 执行轨迹
IF OBJECT_ID(N'dbo.t_pipeline_trace', N'U') IS NULL
    CREATE TABLE dbo.t_pipeline_trace (
        id                  BIGINT IDENTITY(1,1) PRIMARY KEY,
        pipeline_type       NVARCHAR(32) NOT NULL,
        trigger_source      NVARCHAR(100) NOT NULL,
        trigger_user_id     BIGINT NULL,
        status              NVARCHAR(16) NOT NULL DEFAULT 'running',
        steps               NVARCHAR(MAX) NOT NULL,
        total_duration_ms   INT NOT NULL DEFAULT 0,
        total_tokens        INT NOT NULL DEFAULT 0,
        error_message       NVARCHAR(1000) NULL,
        created_at          DATETIME2 NOT NULL DEFAULT (GETDATE()),
        completed_at        DATETIME2 NULL
    );

-- 19. 知识图谱边
IF OBJECT_ID(N'dbo.t_kb_doc_edge', N'U') IS NULL
    CREATE TABLE dbo.t_kb_doc_edge (
        id         BIGINT IDENTITY(1,1) PRIMARY KEY,
        src_doc_id BIGINT NOT NULL,
        dst_doc_id BIGINT NOT NULL,
        relation   NVARCHAR(32) NOT NULL,
        source     NVARCHAR(32) NOT NULL,
        created_by BIGINT NULL,
        created_at DATETIME2 NOT NULL DEFAULT (GETDATE()),
        CONSTRAINT uk_t_kb_doc_edge UNIQUE (src_doc_id, dst_doc_id, relation)
    );

-- 21. 跨会话记忆 — 原子事实
IF OBJECT_ID(N'dbo.t_memory_fact', N'U') IS NULL
    CREATE TABLE dbo.t_memory_fact (
        id             BIGINT IDENTITY(1,1) PRIMARY KEY,
        user_id        BIGINT NOT NULL,
        fact           NVARCHAR(500) NOT NULL,
        tags           NVARCHAR(300) NULL,
        source_session BIGINT NULL,
        pinned         TINYINT NOT NULL DEFAULT 0,
        created_at     DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at     DATETIME2 NULL
    );

-- 22. 会话摘要快照
IF OBJECT_ID(N'dbo.t_session_snapshot', N'U') IS NULL
    CREATE TABLE dbo.t_session_snapshot (
        session_id   BIGINT PRIMARY KEY,
        user_id      BIGINT NOT NULL,
        last_summary NVARCHAR(MAX) NULL,
        updated_at   DATETIME2 NULL
    );

-- 23. 个人数仓：文档元数据与评估表
IF OBJECT_ID(N'dbo.t_doc_meta', N'U') IS NULL
    CREATE TABLE dbo.t_doc_meta (
        id              BIGINT IDENTITY(1,1) PRIMARY KEY,
        doc_id          BIGINT NOT NULL,
        stage           NVARCHAR(20) NOT NULL DEFAULT 'ODS',
        meta_json       NVARCHAR(MAX) NULL,
        score_total     DECIMAL(4,3) NULL,
        score_breakdown NVARCHAR(MAX) NULL,
        confidence      DECIMAL(4,3) NULL,
        signal_weights  NVARCHAR(MAX) NULL,
        score_origin    NVARCHAR(20) NULL,
        manual_score    DECIMAL(4,3) NULL,
        ideal_score     DECIMAL(4,3) NULL,
        ideal_notes     NVARCHAR(255) NULL,
        ideal_at        DATETIME2 NULL,
        feedback_count  INT NOT NULL DEFAULT 0,
        created_at      DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at      DATETIME2 NOT NULL DEFAULT (GETDATE()),
        CONSTRAINT uk_t_doc_meta_doc UNIQUE (doc_id)
    );

-- 24. 个人数仓：分数反馈历史
IF OBJECT_ID(N'dbo.t_score_feedback', N'U') IS NULL
    CREATE TABLE dbo.t_score_feedback (
        id         BIGINT IDENTITY(1,1) PRIMARY KEY,
        doc_id     BIGINT NOT NULL,
        field      NVARCHAR(20) NOT NULL,
        dimension  NVARCHAR(20) NULL,
        old_value  DECIMAL(4,3) NULL,
        new_value  DECIMAL(4,3) NOT NULL,
        created_at DATETIME2 NOT NULL DEFAULT (GETDATE())
    );

-- 25. 个人数仓：维度权重版本
IF OBJECT_ID(N'dbo.t_score_weight', N'U') IS NULL
    CREATE TABLE dbo.t_score_weight (
        id         BIGINT IDENTITY(1,1) PRIMARY KEY,
        version    INT NOT NULL,
        weights    NVARCHAR(MAX) NOT NULL,
        sample_cnt INT NOT NULL,
        mse        DECIMAL(6,5) NULL,
        created_at DATETIME2 NOT NULL DEFAULT (GETDATE()),
        active     TINYINT NOT NULL DEFAULT 0,
        CONSTRAINT uk_t_score_weight_version UNIQUE (version)
    );

-- 健康每日数据
IF OBJECT_ID(N'dbo.t_health_daily', N'U') IS NULL
    CREATE TABLE dbo.t_health_daily (
        id             BIGINT IDENTITY(1,1) PRIMARY KEY,
        date           DATE NOT NULL,
        user_id        BIGINT NOT NULL DEFAULT 1,
        resting_hr     INT NULL,
        sleep_secs     INT NULL,
        sleep_score    DECIMAL(5,2) NULL,
        sleep_quality  INT NULL,
        steps          INT NULL,
        pressure       INT NULL,
        emotion        NVARCHAR(50) NULL,
        attribution    NVARCHAR(MAX) NULL,
        planned_tasks  NVARCHAR(MAX) NULL,
        card_generated TINYINT NOT NULL DEFAULT 0,
        created_at     DATETIME2 NOT NULL DEFAULT (GETDATE()),
        updated_at     DATETIME2 NULL,
        CONSTRAINT uk_t_health_daily_date_user UNIQUE (date, user_id)
    );

-- =============================================================
-- 索引（幂等，单语句 IF）
-- =============================================================

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_ai_session_user' AND object_id = OBJECT_ID(N'dbo.t_ai_session'))
    CREATE INDEX idx_t_ai_session_user ON dbo.t_ai_session(user_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_ai_session_status' AND object_id = OBJECT_ID(N'dbo.t_ai_session'))
    CREATE INDEX idx_t_ai_session_status ON dbo.t_ai_session(status, last_active_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_ai_message_session_seq' AND object_id = OBJECT_ID(N'dbo.t_ai_message'))
    CREATE INDEX idx_t_ai_message_session_seq ON dbo.t_ai_message(session_id, seq);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_kb_personal_doc_user' AND object_id = OBJECT_ID(N'dbo.t_kb_personal_doc'))
    CREATE INDEX idx_t_kb_personal_doc_user ON dbo.t_kb_personal_doc(user_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_kb_org_doc_org' AND object_id = OBJECT_ID(N'dbo.t_kb_org_doc'))
    CREATE INDEX idx_t_kb_org_doc_org ON dbo.t_kb_org_doc(org_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_kb_org_doc_status' AND object_id = OBJECT_ID(N'dbo.t_kb_org_doc'))
    CREATE INDEX idx_t_kb_org_doc_status ON dbo.t_kb_org_doc(review_status);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_pipeline_trace_trigger' AND object_id = OBJECT_ID(N'dbo.t_pipeline_trace'))
    CREATE INDEX idx_t_pipeline_trace_trigger ON dbo.t_pipeline_trace(trigger_source);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_pipeline_trace_status' AND object_id = OBJECT_ID(N'dbo.t_pipeline_trace'))
    CREATE INDEX idx_t_pipeline_trace_status ON dbo.t_pipeline_trace(status, created_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_kb_doc_edge_src' AND object_id = OBJECT_ID(N'dbo.t_kb_doc_edge'))
    CREATE INDEX idx_t_kb_doc_edge_src ON dbo.t_kb_doc_edge(src_doc_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_kb_doc_edge_dst' AND object_id = OBJECT_ID(N'dbo.t_kb_doc_edge'))
    CREATE INDEX idx_t_kb_doc_edge_dst ON dbo.t_kb_doc_edge(dst_doc_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_memory_fact_user' AND object_id = OBJECT_ID(N'dbo.t_memory_fact'))
    CREATE INDEX idx_t_memory_fact_user ON dbo.t_memory_fact(user_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_memory_fact_user_pinned' AND object_id = OBJECT_ID(N'dbo.t_memory_fact'))
    CREATE INDEX idx_t_memory_fact_user_pinned ON dbo.t_memory_fact(user_id, pinned);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_session_snapshot_user' AND object_id = OBJECT_ID(N'dbo.t_session_snapshot'))
    CREATE INDEX idx_t_session_snapshot_user ON dbo.t_session_snapshot(user_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_doc_meta_stage' AND object_id = OBJECT_ID(N'dbo.t_doc_meta'))
    CREATE INDEX idx_t_doc_meta_stage ON dbo.t_doc_meta(stage);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_doc_meta_score' AND object_id = OBJECT_ID(N'dbo.t_doc_meta'))
    CREATE INDEX idx_t_doc_meta_score ON dbo.t_doc_meta(score_total);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_score_feedback_doc' AND object_id = OBJECT_ID(N'dbo.t_score_feedback'))
    CREATE INDEX idx_t_score_feedback_doc ON dbo.t_score_feedback(doc_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_score_feedback_field' AND object_id = OBJECT_ID(N'dbo.t_score_feedback'))
    CREATE INDEX idx_t_score_feedback_field ON dbo.t_score_feedback(field);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'idx_t_health_daily_date' AND object_id = OBJECT_ID(N'dbo.t_health_daily'))
    CREATE INDEX idx_t_health_daily_date ON dbo.t_health_daily(date);
