# 伴生式研发知识中枢

> **结构 + AI，低成本高效**
>
> 你搭骨架，AI 填血肉。你定边界，AI 做边界内的事。你写规则，AI 按规则执行。
> LLM 只出现在不得不理解语义的时刻，其余链路都是结构化的代码逻辑。

基于设计方案实现的 Spring Boot 后端项目。让每一次对话，都自动沉淀为可检索、可分级、可复用的知识资产。

## 功能概览

- **对话编排**：SSE 流式对话、思考链可视化、工具调用循环（健康查询 / 知识搜索 / 文件读取 / 截屏等）
- **知识沉淀**：整编流水线（Slice → Extract → Rewrite → Route），对话自动提取为独立文档
- **统一检索**：向量 + 图谱展开 + 可信度加权，本地 ONNX 向量化（数据不出本机）
- **跨会话记忆**：滚动摘要 + 事实提取，AI 记得你上周说过什么
- **双库分层**：Karpathy 库（可执行能力）/ RAG 库（可参考知识）
- **扩展能力**：健康数据同步（华为 / Intervals.icu）、语音（TTS / Whisper）、Wikidata 查询、知识评分系统
- **安全**：JWT 无状态认证，API Key AES 加密落库

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Spring Boot 3.2.5 · Java 17 · MyBatis-Plus |
| 数据库 | **SQL Server 2022**（Express 亦可） |
| AI | Claude / DeepSeek（双模切换）· 本地 ONNX 向量模型（BGE-Small-ZH-v1.5） |
| 存储 | SQL Server · FAISS 向量索引 · Neo4j 图谱（可选）· MinIO 对象存储 |
| 安全 | Spring Security · JWT · AES |
| 前端 | Vue 3 · Vite · Ant Design Vue（`oh-knowledge-hub-frontend/` 目录） |

## 快速启动

### 前置条件

- JDK 17+
- Maven 3.8+
- SQL Server（2022 Express 即可），已创建数据库 `oh_knowledge_hub`

### 启动步骤

1. 配置环境变量（或直接修改 `src/main/resources/application-dev.yml`）：

| 变量 | 说明 | 示例 |
|---|---|---|
| `SQLSERVER_PASSWORD` | sa 密码 | 你的密码 |
| `DEEPSEEK_API_KEY` / `CLAUDE_API_KEY` | 模型 API Key | sk-xxx |
| `LLM_CONFIG_KEY` | AES 密钥（API Key 加密） | 任意 32 字节字符串 |

2. 启动（IDEA 运行 `OHKnowledgeHubApplication`，或命令行）：

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

3. 首次启动自动执行 `db/schema.sql` 建表（幂等），并创建默认管理员账号

启动后访问：
- API: http://localhost:8080/api/v1
- 接口文档: http://localhost:8080/api/v1/doc.html （Knife4j）
- Swagger 原生: http://localhost:8080/api/v1/swagger-ui.html

默认账号：`admin / admin123`（首次部署请修改）

### 前端启动（可选）

```bash
cd oh-knowledge-hub-frontend
npm install
npm run dev   # http://localhost:5173，/api 代理到后端 8080
```

## 项目结构

```
oh-knowledge-hub/
├── src/main/java/com/oh/knowledgehub/
│   ├── config/           # 装配层：配置映射 / 启动初始化 / ORM / 安全认证
│   │   └── auth/         #   SecurityConfig / JwtUtil / JwtAuthenticationFilter
│   ├── controller/       # 接口层：对话 / 知识库 / 图谱 / 健康 / 语音 / 评分等
│   ├── service/          # 业务层
│   │   ├── curation/     #   整编流水线：Slicer → Extractor → Rewriter → Router
│   │   ├── search/       #   统一检索引擎：向量 + 图谱 + 可信度加权
│   │   ├── memory/       #   跨会话记忆：滚动摘要 / 事实提取 / 文件编译
│   │   ├── embedding/    #   本地 ONNX 向量化：Tokenizer / FlatVectorIndex
│   │   ├── health/       #   健康数据：Intervals.icu 同步 / 日记提取 / 卡片生成
│   │   ├── voice/        #   语音：TTS 合成 / Whisper 识别
│   │   └── graph/        #   知识图谱：关联挂链 / 边回填
│   ├── llm/              # AI 层：LlmClient 双模切换 / ToolAgent 工具循环
│   ├── workspace/        # KbRetrievalGateway：唯一检索入口
│   ├── signal/           # 记忆触发：异步总结与编译
│   ├── entity/           # 数据库实体（MyBatis-Plus）
│   ├── mapper/           # 数据访问（BaseMapper + 手写 SQL）
│   └── enums/ dto/ common/  # 枚举 / 传输对象 / 统一响应
├── src/main/resources/
│   ├── application.yml / application-dev.yml
│   ├── db/schema.sql     # SQL Server 建表脚本（幂等）
│   └── prompts/          # LLM Prompt 模板
├── models/               # 本地 ONNX 向量模型（bge-small-zh-v1.5，不入库）
└── pom.xml
```

## 核心 API

| 分组 | 路径 | 说明 |
|---|---|---|
| 认证 | `/auth` | 登录 / 注册，JWT 签发 |
| 对话 | `/ai` | SSE 流式对话、会话管理 |
| 个人库 | `/kb/personal` | 个人文档 CRUD、语义搜索、MD 导入 |
| 小组库 | `/kb/org` | 共享文档浏览 |
| 图谱 | `/kb/graph` | 知识图谱：关联、回填、可视化数据 |
| 整编 | `/kb/curate` | 触发知识提取流水线 |
| 健康 | `/health` | 每日健康数据查询 |
| 记忆 | `/memory` | 记忆文件读写 |
| 语音 | `/voice` | TTS / ASR |
| 评分 | `/score` | 文档评分与权重优化 |
| 系统 | `/config` `/prompt` `/profile` `/image` `/changelog` | 配置 / 提示词 / 档案 / 图片 / 日志 |

## 设计哲学

### 结构 + AI，低成本高效

LLM 只做两件事：理解语义、生成内容。参数提取、路由分发、能力调用、数据校验，全部由结构化代码完成。能写代码解决的，不调用模型。

### 双库分层

| 层级 | 定位 | 形态 | 使用方式 |
|------|------|------|----------|
| **Karpathy 库** | 可执行能力 | 可调用的 API/函数 | AI 直接调用，0 LLM 开销 |
| **RAG 库** | 可参考知识 | 文档/Markdown | AI 阅读后理解引用 |

### 知识沉淀闭环

```
对话 → 提取 → 审核 → 分流
                        ├→ 可执行? → Karpathy 库（API 注册）
                        └→ 可参考? → RAG 库（可信度标注）
```

## 部署安全注意事项

- 首次部署请修改默认管理员账号密码（代码默认 admin/admin123，可通过环境变量 ADMIN_DEFAULT_PASSWORD 覆盖）
- SQL Server sa 密码通过环境变量 SQLSERVER_PASSWORD 注入，勿使用默认值
- JWT 签名密钥（oh.kb.jwt-secret）与 AES 密钥（LLM_CONFIG_KEY）必须配置环境变量，切勿使用代码内 fallback 默认值
- 数据源、模型密钥等全部通过环境变量配置，详见 application-dev.yml / application.yml
