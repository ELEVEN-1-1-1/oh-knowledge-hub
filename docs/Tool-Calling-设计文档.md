# Tool Calling 工具调用系统设计

> 版本 v1.0 | 2026-07-14
>
> 让 LLM 能主动调用系统内的各种能力（查健康、出行程、搜知识、语音），而非仅靠 prompt 注入。

---

## 一、目标

在不改动前端、不动现有 Service、不新增数据库表的前提下，新增三个 Java 类 + 修改两个现有类，实现 LLM 对系统能力的自主调用。

---

## 二、架构概览

```
用户消息
  → ChatOrchestrator.streamChat()  拼 context + tools 定义
  → ToolAgent.handle()             预检轮：LLM 决定是否需要工具
      ├── 不需要工具 → 返回 null → 继续原 SSE 流式
      └── 需要工具 → ToolRouter 执行 → 结果回传 LLM → 循环直到 LLM 不再要工具
           → 工具结果注入 enrichedContent → SSE 流式输出最终回复
```

---

## 三、组件设计

### 3.1 ToolDefinition — 工具元数据

```java
public record ToolDefinition(
    String name,           // get_today_health
    String description,    // "查询指定日期的身体数据，返回静息心率、睡眠评分、步数"
    JsonNode parameters    // JSON Schema 格式的参数定义
) {
    public static ToolDefinition of(String name, String desc, String paramsJson) {
        return new ToolDefinition(name, desc, objectMapper.readTree(paramsJson));
    }
}
```

### 3.2 ToolRouter — 按名路由到 Service

```java
@Component
@RequiredArgsConstructor
public class ToolRouter {

    private final HealthDailyMapper healthDailyMapper;
    private final KbRetrievalGateway kbGateway;
    private final PlanCardGenerateService planCardService;

    public String execute(String toolName, String argumentsJson, Long userId) {
        JsonNode args = objectMapper.readTree(argumentsJson);
        switch (toolName) {
            case "get_today_health"     -> { return queryHealth(userId, args); }
            case "get_health_card"      -> { return getCard(userId, args); }
            case "search_knowledge"     -> { return searchKb(userId, args); }
            case "get_weekly_health"    -> { return weeklyHealth(userId, args); }
            default -> { return "{\"error\":\"未知工具: " + toolName + "\"}"; }
        }
    }
    // 每个 case 里：解析参数 → 调现有 Service → 格式化 JSON 返回
}
```

关键约束：
- 每个 case 只能调已存在的 Service 方法，不新增业务逻辑
- 返回格式固定为 JSON 字符串，方便 LLM 解析
- 参数校验在 case 内部做，失败返回 `{"error":"..."}`，不抛异常

### 3.3 ToolAgent — 工具调用主循环

```java
@Component
@RequiredArgsConstructor
public class ToolAgent {

    private final LlmClient llmClient;
    private final ToolRouter toolRouter;
    private static final int MAX_ITERATIONS = 5;

    /**
     * 执行工具调用预检。
     * @return 工具执行结果文本（注入 enrichedContent），如果不需要工具则返回 null
     */
    public String handle(String userMessage, List<Message> history,
                         List<ToolDefinition> tools, Long userId) {

        List<Map<String, Object>> messages = buildMessages(userMessage, history);
        int iteration = 0;

        while (iteration < MAX_ITERATIONS) {
            String response = llmClient.chatWithTools(messages, tools);

            if (!hasToolCalls(response)) {
                return null;  // LLM 直接回答了，不需要工具
            }

            List<ToolCall> calls = parseToolCalls(response);
            for (ToolCall tc : calls) {
                String result = toolRouter.execute(tc.name, tc.arguments, userId);
                messages.add(Map.of("role", "tool", "tool_call_id", tc.id, "content", result));
            }
            iteration++;
        }
        return null;  // 超过最大轮次，放弃
    }
}
```

**死循环保护**：`MAX_ITERATIONS = 5`，超过后不再循环，返回 null 走正常流式。

**不需要工具的情况**：LLM 第一轮直接返回文字 → `hasToolCalls()` 为 false → 返回 null → ChatOrchestrator 直接走 SSE。

---

## 四、LlmClient 改动

新增方法：

```java
public String chatWithTools(List<Map<String, Object>> messages,
                            List<ToolDefinition> tools) {
    Map<String, Object> body = buildOpenAiBody(getChatModel(), null, null, false);
    body.put("messages", messages);
    body.put("tools", tools.stream().map(this::toApiFormat).toList());
    body.put("tool_choice", "auto");
    return doDeepSeekSync(body);
}

private Map<String, Object> toApiFormat(ToolDefinition td) {
    return Map.of(
        "type", "function",
        "function", Map.of(
            "name", td.name(),
            "description", td.description(),
            "parameters", td.parameters()
        )
    );
}
```

与现有 `deepSeekSync` 共用同一条 `doDeepSeekSync` 管道，仅请求体多两个字段。

---

## 五、ChatOrchestrator 改动

在 `streamChat()` 的现有流程中，拼完 `enhancedSystem` 和 `claudeMessages` 之后、调 LLM 流式之前，插入预检：

```java
// 新增：工具调用预检
List<ToolDefinition> tools = ToolDefinitions.getAll();
String toolResult = toolAgent.handle(userContent, historyMessages, tools, userId);

if (toolResult != null) {
    // LLM 通过工具拿到了数据，注入 enrichedContent
    enrichedContent = userContent + "\n\n[系统已通过下列工具查询到数据]\n" + toolResult;
}

// 后续保持现有逻辑不变 —— SSE 流式返回
```

**不改动**：SSE 流式逻辑、RAG 检索、历史摘要、记忆触发——全都不变。

---

## 六、首批工具定义

| 工具名 | 参数 | 调用的现有 Service |
|---|---|---|
| `get_today_health` | `date` (选填，默认今天) | `HealthDailyMapper.findByDate()` |
| `get_weekly_health` | `from`, `to` | `HealthDailyMapper` + 基线计算 |
| `get_health_card` | `date` | `KbPersonalDocMapper` 查 Area/Health |
| `search_knowledge` | `query` | `KbRetrievalGateway.searchPersonalDocs()` |
| `get_plan_card` | `date` | `KbPersonalDocMapper` 查 Project/日计划 |

**不首批接入**：语音（Whisper/TTS）需要前端协调，放在第二阶段。

---

## 七、错误处理

| 场景 | 策略 |
|---|---|
| 工具执行抛异常 | ToolRouter catch → 返回 `{"error":"..."}` |
| LLM 传错参数格式 | 校验 → 返回 `{"error":"参数格式错误，期望 ..."}` |
| 死循环 | `MAX_ITERATIONS = 5`，超时强制退出 |
| 上下文爆炸 | 工具结果超过 2000 字时截断，加 `(truncated)` 标记 |
| 中断恢复 | 前端新消息到达时 AbortController 同步终止 ToolAgent |

---

## 八、局限性及缓解措施

| 局限 | 缓解 |
|---|---|
| 延迟增加 1-2s | 简单对话（无关键词）跳过预检 |
| API 成本翻倍 | 预检用 deepseek-v4-flash |
| 工具幻觉 | 系统提示约束 + 结果校验 |
| 10+ 工具后识别退化 | 首批只上 5 个，稳定后再加 |
| 无反馈等待 | 预检期间可返回 "正在查询数据…" 过渡文本 |

---

## 九、不改动清单

- ❌ 前端 ChatView / ChatPanel
- ❌ 数据库表结构
- ❌ 现有 Service 业务逻辑
- ❌ SSE 流式管道
- ❌ MemoryTrigger
- ❌ RAG 检索链路

---

## 十、文件清单

| 文件 | 类型 | 行数估计 |
|---|---|---|
| `llm/ToolDefinition.java` | 新建 | ~30 |
| `llm/ToolRouter.java` | 新建 | ~120 |
| `llm/ToolAgent.java` | 新建 | ~80 |
| `llm/LlmClient.java` | 修改 | +40 |
| `service/ChatOrchestrator.java` | 修改 | +15 |
