# 伴生式研发知识中枢 v0.3

> **结构 + AI，低成本高效**
>
> 你搭骨架，AI 填血肉。你定边界，AI 做边界内的事。你写规则，AI 按规则执行。
> LLM 只出现在不得不理解语义的时刻，其余链路都是结构化的代码逻辑。

基于设计方案实现的 Spring Boot 后端项目。

## 快速启动

### 前置条件

- JDK 17+
- Maven 3.8+
- (可选) Docker — 用于启动 Milvus / Neo4j / MinIO

### 方式一：直接启动（H2 内存数据库）

```bash
# 项目根目录下
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

启动后访问：
- API: http://localhost:8080/api/v1
- Swagger: http://localhost:8080/api/v1/swagger-ui.html
- H2 Console: http://localhost:8080/api/v1/h2-console

### 方式二：双击 start.bat

Windows 用户直接在项目根目录双击 `start.bat`。

## 项目结构

```
oh-knowledge-hub/
├── src/main/java/com/oh/knowledgehub/
│   ├── config/           # 配置类（Claude/Milvus/Neo4j/MinIO）
│   ├── common/           # 通用 Result / 异常处理
│   ├── enums/            # 8 个枚举
│   ├── entity/           # 14 个数据实体
│   ├── mapper/           # MyBatis-Plus Mapper
│   ├── llm/              # Claude API 封装
│   ├── workspace/        # v0.3 严格分流（Filter + AccessChecker + RetrievalGateway）
│   ├── signal/           # v0.3 无感捕捉（SignalDetector + Hook + Scheduler）
│   ├── diffuse/          # v0.3 扩散建议（三路召回 + SemanticReranker + SSE）
│   ├── service/          # 核心业务（Chat/Curation/Embedding/Vault）
│   │   └── curation/     # 整编流水线五步
│   └── controller/       # 7 个 REST/SSE Controller
├── src/main/resources/
│   ├── application.yml
│   ├── application-dev.yml  # H2 内存数据库 profile
│   ├── db/schema.sql        # MySQL 初始化 DDL
│   └── prompts/             # 9 个 LLM Prompt 模板
└── pom.xml
```

## 核心 API

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /ai/sessions | 创建对话会话 |
| POST SSE | /ai/sessions/{id}/messages | 流式对话 |
| POST | /kb/curate/{sessionId} | 触发整编流水线 |
| GET | /kb/signals | 查看候选区信号 |
| GET/POST | /kb/personal/docs | 个人库 CRUD |
| GET | /kb/org/docs | 小组库浏览 |
| GET/POST | /kb/workspaces | 工作区管理 |
| POST | /kb/workspaces/{id}/bridge | 建立跨区桥 |
| GET SSE | /kb/diffuse/realtime | 实时扩散建议 |

## 测试

```bash
mvn test
```

CI 强制测试 `WorkspaceIsolationTest`：验证 STRICT 工作区之间数据严格隔离。

## v0.3 核心特性

1. **无感捕捉** — 对话旁路监听，SignalDetector (Haiku) 800ms 内判断是否含知识信号
2. **严格分流** — X-Workspace-Id 头 → Filter → AccessChecker → Gateway 三重校验
3. **扩散性建议** — 看 A 文档时 SSE 推送语义联想，首条 P95 < 800ms

## 设计哲学

### 结构 + AI，低成本高效

LLM 只做两件事：理解语义和生成内容。其余的一切——参数提取、路由分发、能力调用、数据校验——都由结构化的代码逻辑完成。

### 双库分层

| 层级 | 定位 | 形态 | 使用方式 |
|------|------|------|----------|
| **Karpathy 库** | 可执行能力 | 可调用的 API/函数 | AI 直接调用，0 LLM 开销 |
| **RAG 库** | 可参考知识 | 文档/Markdown | AI 阅读后理解引用 |

Karpathy 库的内容经过人工验证、原子化拆分、互链关联，每条都是一个可执行的对外接口。
RAG 库的内容按可信度分层标注，供 LLM 在缺乏确定答案时参考。

### 知识沉淀闭环

```
对话 → 提取 → 审核 → 分流
                        ├→ 可执行? → Karpathy 库（API 注册）
                        └→ 可参考? → RAG 库（可信度标注）
```

## ����ȫע������

- �״β������޸�Ĭ�Ϲ���Ա�˺����루����Ĭ�� admin/admin123����ͨ���������� ADMIN_DEFAULT_PASSWORD ���ǣ�
- SQL Server sa ����ͨ���������� SQLSERVER_PASSWORD ע�룬��ʹ��Ĭ��ֵ
- JWT ǩ����Կ��oh.kb.jwt-secret���� AES ��Կ��LLM_CONFIG_KEY���������û�������������ʹ�ô����� fallback Ĭ��ֵ
- ����Դ��ģ����Կ��ȫ��ͨ�������������ã���� application-dev.yml / application.yml

