# OH Knowledge Hub — 项目结构总览

> 生成时间：2026-07-02
> 项目版本：0.3.0-SNAPSHOT

---

## 一、后端（oh-knowledge-hub）

```
oh-knowledge-hub/
├── pom.xml                              # Maven 构建，Spring Boot 3.2.5 + Java 17
├── start.bat                            # Windows 启动脚本
├── mvnw / maven-settings.xml            # Maven Wrapper
│
├── src/main/java/com/oh/knowledgehub/
│   ├── OHKnowledgeHubApplication.java   # 入口
│   │
│   ├── common/                          # 通用基础设施
│   │   ├── Result.java                  # 统一 API 响应包装 {code, msg, data}
│   │   ├── PageResult.java              # 分页响应
│   │   └── exception/                   # 全局异常处理
│   │       ├── BusinessException.java
│   │       └── GlobalExceptionHandler.java
│   │
│   ├── config/                          # 框架配置
│   │   ├── KbProperties.java            # @ConfigurationProperties(oh.kb.*) — 所有业务配置的集中映射
│   │   ├── DataInitializer.java         # 启动时初始化默认用户、工作区、LLM 配置
│   │   ├── MyBatisPlusConfig.java
│   │   ├── WebSocketConfig.java
│   │   ├── AutoFillMetaObjectHandler.java
│   │   └── auth/                        # JWT 认证
│   │       ├── SecurityConfig.java
│   │       ├── JwtUtil.java
│   │       ├── JwtAuthenticationFilter.java
│   │       ├── AesEncryptor.java        # API Key 加密存储
│   │       └── CustomUserDetailsService.java
│   │
│   ├── controller/                      # REST API 层
│   │   ├── AuthController.java          # 登录/注册
│   │   ├── ChatController.java          # 对话 SSE 端点
│   │   ├── ConfigController.java        # LLM 设置 + 健康数据配置
│   │   ├── ImageController.java         # 图片上传/静态服务
│   │   ├── ProfileController.java        # 用户个人资料
│   │   ├── PromptController.java         # 系统 prompt 管理
│   │   ├── WorkspaceController.java
│   │   ├── PersonalKbController.java     # 个人知识库 CRUD
│   │   ├── OrgKbController.java          # 组织知识库 CRUD
│   │   ├── CurationController.java       # 整编（Signal → Extract → Rewrite → Store）
│   │   ├── GraphController.java          # 知识图谱查询
│   │   ├── ProjectApiDocController.java  # 项目 API 文档管理
│   │   ├── ChangelogController.java
│   │   ├── MemoryHealthController.java
│   │   └── DiffuseRailController.java
│   │
│   ├── entity/                          # MyBatis-Plus 实体（表映射）
│   │   ├── LlmConfig.java               # t_llm_config — LLM 配置（provider/apiKey/baseUrl/各模型槽位）
│   │   ├── User.java
│   │   ├── AiSession.java / AiMessage.java
│   │   ├── KbWorkspace.java / KbWorkspaceBridge.java
│   │   ├── KbPersonalDoc.java / KbOrgDoc.java / KbProjectApiDoc.java
│   │   ├── KbDocEdge.java / KbGraphEdge.java / KbSuggestedEdge.java
│   │   ├── KbInsight.java / KbReviewQueue.java / KbWorkflow.java / KbWorkflowRun.java
│   │   ├── MemoryFact.java / SessionSnapshot.java / PipelineTrace.java
│   │   └── HealthRecord.java / SystemChangelog.java
│   │
│   ├── mapper/                          # MyBatis Mapper
│   │   ├── LlmConfigMapper.java         # 只有 findByUserId 一个自定义方法
│   │   ├── UserMapper.java
│   │   └── ...（每个 entity 一个 mapper）
│   │
│   ├── enum/                            # 枚举
│   │   ├── ChatMode.java                # GENERAL / MEMORY / CURATION
│   │   ├── DocScope.java / ReviewStatus.java / InsightType.java
│   │   ├── SignalType.java              # KNOWLEDGE / DECISION / CODE / API / PITFALL / NONE
│   │   └── WorkspaceType.java / WorkspaceIsolation.java / BridgeDirection.java
│   │
│   ├── llm/                             # LLM 通信层 ★ 核心
│   │   ├── LlmClient.java               # 统一 LLM 客户端 — chat 同步/流式 + describeImage
│   │   ├── LlmMessages.java             # Claude Messages API 的 DTO（Request/Response/StreamEvent）
│   │   └── PromptTemplates.java         # 从 prompts/ 加载模板，支持 {{var}} 替换
│   │
│   ├── service/                         # 业务服务层
│   │   ├── ChatOrchestrator.java        # ★ 对话编排核心 — SSE 流式 + RAG + 上下文压缩 + 图片描述
│   │   ├── ConversationStore.java       # 会话/消息的 DB 读写
│   │   ├── EmbeddingService.java        # 本地 ONNX 向量化
│   │   ├── MarkdownVault.java           # Markdown 文件操作
│   │   ├── PipelineTracer.java          # Pipeline 执行跟踪
│   │   ├── ApiDocBuilder.java           # 自动生成 API 文档
│   │   ├── curation/                    # 知识整编流水线
│   │   │   ├── CurationPipeline.java    # 编排：Router → Slicer → Extractor → Rewriter
│   │   │   ├── Router.java              # 判断是否值得落库
│   │   │   ├── Slicer.java              # 切分长文档
│   │   │   ├── Extractor.java           # LLM 提取结构化知识
│   │   │   └── Rewriter.java            # LLM 改写为独立可读的文档
│   │   ├── embedding/                   # 向量化基础设施
│   │   │   ├── BertTokenizer.java
│   │   │   ├── FlatVectorIndex.java
│   │   │   └── VectorIndexManager.java
│   │   ├── graph/                       # 知识图谱
│   │   │   ├── GraphLinker.java
│   │   │   ├── EdgeBackfillService.java
│   │   │   └── WikilinkParser.java
│   │   ├── memory/                      # 跨会话记忆
│   │   │   ├── MemoryFactService.java
│   │   │   ├── FactExtractService.java
│   │   │   ├── RollingSummaryService.java
│   │   │   └── FileCompileService.java
│   │   ├── health/                      # 华为健康数据同步
│   │   │   ├── HuaweiHealthClient.java
│   │   │   ├── HealthDataSyncTask.java
│   │   │   ├── HealthSummary.java
│   │   │   └── HealthReportFormatter.java
│   │   └── search/                      # 全文检索
│   │       ├── SearchService.java
│   │       └── SearchResult.java
│   │
│   ├── signal/                          # 信号系统（后台异步触发）
│   │   ├── MemoryTickScheduler.java     # 定时触发记忆构建
│   │   └── MemoryTrigger.java           # 对话结束后异步触发记忆提取
│   │
│   ├── dto/                             # 数据传输对象
│   │   └── GraphEdge.java / GraphNode.java / GraphVizResponse.java / SubgraphResponse.java
│   │
│   └── workspace/                       # 工作区上下文
│       ├── KbRetrievalGateway.java      # RAG 检索网关（向量+图谱+全文 三路召回）
│       ├── WorkspaceContext.java
│       ├── WorkspaceContextFilter.java
│       └── WorkspaceAccessChecker.java
│
├── src/main/resources/
│   ├── application.yml                  # 主配置（含所有组件的默认值）
│   ├── application-dev.yml              # 开发环境覆盖（dev 用 deepseek + 本地中转站）
│   ├── db/schema.sql                    # 建表 DDL
│   └── prompts/                         # LLM Prompt 模板（.md 文件）
│       ├── signal_detect.md
│       ├── curation_extract.md / curation_rewrite.md / curation_classify.md
│       ├── diffuse_explore.md
│       └── project_analyze_*.md（4 个阶段）
│
├── data/                                # 运行时数据（gitignore）
│   ├── images/                          # 用户上传的图片
│   ├── memory/                          # 跨会话记忆持久化
│   ├── profile/                         # 用户 profile
│   ├── prompt/                          # 自定义 prompt
│   ├── vector-index/                    # FAISS 向量索引文件
│   └── faiss-index/                     # 旧版索引（兼容）
│
├── models/                              # 嵌入式模型文件
│   └── bge-small-zh-v1.5/              # 本地 embedding 模型（ONNX + tokenizer）
│
└── docs/
    └── parallel-dev-methodology.md
```

---

## 二、前端（oh-knowledge-hub-frontend）

```
oh-knowledge-hub-frontend/
├── package.json                 # Vue 3 + Vite 5 + Ant Design Vue 4 + Pinia + Vue Router
├── vite.config.js               # 开发代理 /api → localhost:8080
├── index.html                   # 入口 HTML
├── start.bat
│
├── src/
│   ├── main.js                  # Vue 应用挂载
│   ├── App.vue                  # 根组件（布局容器）
│   │
│   ├── api/                     # 后端 API 封装（axios）
│   │   ├── request.js           # axios 实例（拦截器 + token 注入）
│   │   ├── auth.js              # 登录/注册
│   │   ├── config.js            # LLM 配置 get/update + 健康配置
│   │   ├── chat.js              # 对话 SSE 流
│   │   ├── kb.js                # 知识库 CRUD
│   │   ├── workspace.js         # 工作区相关
│   │   └── changelog.js
│   │
│   ├── router/
│   │   └── index.js             # 路由表 + 守卫（未登录 → /login）
│   │
│   ├── stores/                  # Pinia 状态
│   │   ├── workspace.js         # 当前工作区 ID
│   │   └── signal.js            # 知识信号
│   │
│   ├── views/                   # 页面组件
│   │   ├── LoginView.vue
│   │   ├── ChatView.vue         # 对话页面（引用 ChatPanel）
│   │   ├── SettingsView.vue     # LLM 配置 + 健康配置（模型槽位选型）
│   │   ├── ProfileSettingsView.vue  # 个人资料
│   │   ├── PromptSettingsView.vue   # 系统 prompt 自定义
│   │   ├── PersonalKbView.vue   # 个人知识库列表
│   │   ├── DocDetailView.vue    # 知识文档详情
│   │   ├── OrgKbView.vue        # 组织知识库
│   │   ├── WorkspaceView.vue    # 工作区管理
│   │   ├── GraphView.vue        # 知识图谱可视化（@antv/g6）
│   │   ├── ProjectApiDocView.vue
│   │   └── ChangelogView.vue
│   │
│   ├── components/              # 可复用组件
│   │   ├── ChatPanel.vue        # ★ 对话主面板（消息列表 + 输入框 + 图片上传）
│   │   ├── WorkspaceSwitcher.vue
│   │   └── layout/
│   │       ├── AppHeader.vue
│   │       ├── AppSidebar.vue
│   │       └── PageLayout.vue
│   │
│   ├── styles/
│   │   ├── global.css
│   │   └── theme.css
│   │
│   └── utils/
│       └── md.js                # Markdown 渲染工具
│
└── public/
    └── favicon.svg
```

---

## 三、项目流程简述

### 3.1 用户发送一条消息的完整链路

```
用户输入文本 + 选图
    │
    ▼
ChatPanel.vue ──── SSE ────► ChatController.streamChat()
    │                              │
    │                              ▼
    │                     ChatOrchestrator.streamChat()
    │                              │
    │                     ┌────────┴────────┐
    │                     │                  │
    │                     ▼                  ▼
    │               有图片？           ConversationStore
    │                     │            存消息历史
    │                     ▼
    │           ImageController     ← 图片上传
    │              .upload()
    │                     │
    │                     ▼
    │         LlmClient.describeImage()  ★ 视觉
    │              (base64 → 文字描述)
    │              └ 失败时 fallback lightModel
    │                     │
    │                     ▼
    │            消息内容增强: 原文本 + [图片描述]
    │                     │
    │                     ▼
    │              RAG 检索 (KbRetrievalGateway)
    │              ├─ Milvus 向量召回
    │              ├─ Neo4j 图谱关联
    │              └─ 全文搜索
    │                     │
    │                     ▼
    │              上下文组装
    │              ├─ 系统 prompt（含用户 profile）
    │              ├─ RAG 结果
    │              ├─ 跨会话记忆
    │              ├─ 压缩摘要（旧历史）
    │              └─ 最近 N 轮原文
    │                     │
    │                     ▼
    │             LlmClient.streamChat()   ★ 核心对话
    │             ├─ OpenAI 兼容 (DeepSeek/GPT)
    │             └─ Claude (Anthropic)
    │                     │
    │                     ▼
    │              SSE 流式返回前端
    │                     │
    │                     ▼
    │             消息入库 + 触发信号检测
    │                     │
    └─────────────────────┘
                          │
                          ▼
                    用户看到流式回复
                          │
                          ▼
                 后台异步（MemoryTrigger）
                 ├─ SignalDetect → 判断是否值得沉淀
                 ├─ FactExtract → 提取跨会话记忆
                 └─ CurationPipeline → 知识整编入库
```

### 3.2 关键数据流

| 阶段 | 输入 | 处理 | 输出 |
|------|------|------|------|
| 配置 | Provider + API Key + 模型名 | LlmClient.reconfigure() 构建 webClient | 一个全局 WebClient 实例 |
| 对话 | 文本 (+ 图片) | ChatOrchestrator 组装上下文 + 调用 LLM | SSE 流式文本 |
| 视觉 | 图片文件 → base64 | LlmClient.describeImage() | 四段式文字描述（概述/文字/布局/数据） |
| 知识 | 对话历史 | CurationPipeline (Router→Extractor→Rewriter) | 结构化 Markdown 笔记 |
| 记忆 | 关键事实 | FactExtractService + LLM | 压缩的跨会话摘要 |
| 检索 | 用户输入 | KbRetrievalGateway 三路召回 | 相关文档片段 |

### 3.3 技术栈一览

| 层 | 技术 |
|----|------|
| 后端框架 | Spring Boot 3.2.5 + Java 17 |
| ORM | MyBatis-Plus 3.5.6 |
| 数据库 | MySQL 8 + Milvus 向量库 + Neo4j 图库 |
| 对象存储 | MinIO（本地 S3 兼容） |
| 向量模型 | BGE-Small-ZH-v1.5（本地 ONNX 推理） |
| LLM 通信 | WebClient（Reactive）— SSE 流式接收 |
| 认证 | JWT + Spring Security |
| 前端框架 | Vue 3 + Vite 5 |
| UI 库 | Ant Design Vue 4 |
| 状态 | Pinia |
| 图谱可视化 | @antv/g6 |
| API 文档 | Knife4j (Swagger) |
| 健康同步 | 华为 Health Kit OAuth 2.0 |

### 3.4 当前架构的核心问题（以视觉模型为例）

```
LlmClient 是单例，只维护一个全局 webClient
    │
    ├── chat 请求用它         → 正常（DeepSeek/Claude 格式明确）
    ├── vision 请求也用它     → 问题：借道全局 client，无法独立配置
    │     └─ 分流方式：startsWith("claude") ? claude : openai
    │                        → 粗放，不支持 Gemini 等第三方
    └── describeImage 失败后 fallback 到 lightModel
                             → 设计错误：lightModel 是聊天模型，不是视觉模型
```

详见同目录下的 `VISION_REFACTOR_PLAN.md`。
