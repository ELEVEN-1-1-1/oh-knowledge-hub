package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 工具调用主循环 — 处理 LLM 返回的 tool_calls，执行后将结果回传。
 *
 * <p>通过 SseEmitter 将工具执行过程实时推送到前端思考链。
 * emitter 为 null 时退化为无可视化模式。
 *
 * <p>最多 5 轮循环，防止 LLM 死循环。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ToolAgent {

    private final LlmClient llmClient;
    private final ToolRouter toolRouter;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final int MAX_ITERATIONS = 5;

    /**
     * 执行工具调用。
     *
     * @param emitter 可选的 SSE 发射器，非 null 时每步发送 thought 事件
     * @return 工具查询到的数据文本（注入 enrichedContent），如果没有工具调用则返回 null
     */
    public String handle(String systemPrompt, String userMessage, List<LlmMessages.Message> history,
                         List<ToolDefinition> tools, Long userId, SseEmitter emitter) {
        List<Map<String, Object>> messages = buildMessages(systemPrompt, userMessage, history);
        int iterations = 0;
        AtomicInteger stepCount = new AtomicInteger(0);
        long startTime = System.currentTimeMillis();
        boolean anyToolCalled = false;

        while (iterations < MAX_ITERATIONS) {
            log.info("[ToolAgent] 第 {} 轮 tool calling", iterations + 1);
            String response = llmClient.chatWithTools(messages, tools);
            if (response == null || response.isBlank()) break;

            try {
                JsonNode root = objectMapper.readTree(response);
                JsonNode choices = root.path("choices");
                if (!choices.isArray() || choices.isEmpty()) break;

                JsonNode choice = choices.get(0);
                String finishReason = choice.path("finish_reason").asText();

                if (!"tool_calls".equals(finishReason)) break;

                JsonNode toolCalls = choice.path("message").path("tool_calls");
                if (!toolCalls.isArray()) break;

                anyToolCalled = true;
                StringBuilder results = new StringBuilder();

                for (JsonNode tc : toolCalls) {
                    String callId = tc.path("id").asText();
                    String name = tc.path("function").path("name").asText();
                    String arguments = tc.path("function").path("arguments").asText();

                    stepCount.incrementAndGet();

                    // 发送 thought：准备执行工具
                    sendThought(emitter, "🔧", describeAction(name));
                    sendToolCall(emitter, name);

                    log.info("[ToolAgent] LLM 调用工具: {} (args={})", name, arguments);
                    String result = toolRouter.execute(name, arguments, userId);

                    // 判断结果
                    boolean success = isSuccess(result);
                    sendThought(emitter, success ? "✔" : "✘",
                            success ? describeDone(name) : describeTool(name) + "失败");

                    // 追加 assistant 的 tool_call 消息
                    Map<String, Object> assistantMsg = new LinkedHashMap<>();
                    assistantMsg.put("role", "assistant");
                    assistantMsg.put("tool_calls", List.of(tc));
                    messages.add(assistantMsg);

                    // 追加 tool 结果消息
                    Map<String, Object> toolMsg = new LinkedHashMap<>();
                    toolMsg.put("role", "tool");
                    toolMsg.put("tool_call_id", callId);
                    toolMsg.put("content", result);
                    messages.add(toolMsg);

                    results.append("[").append(name).append("] ").append(result).append("\n");
                }
                iterations++;

            } catch (Exception e) {
                log.error("[ToolAgent] 解析 LLM 响应失败: {}", e.getMessage());
                sendThought(emitter, "✘", "思考过程出错");
                break;
            }
        }

        if (!anyToolCalled) {
            sendThought(emitter, "✨", "无需工具，直接回复");
        }

        long duration = System.currentTimeMillis() - startTime;
        sendThinkingEnd(emitter, stepCount.get(), duration);

        if (iterations >= MAX_ITERATIONS) {
            log.warn("[ToolAgent] 达到最大迭代次数 {}, 退出", MAX_ITERATIONS);
        }

        if (anyToolCalled) {
            StringBuilder out = new StringBuilder();
            for (Map<String, Object> msg : messages) {
                if ("tool".equals(msg.get("role"))) {
                    out.append(msg.get("content")).append("\n");
                }
            }
            return out.toString();
        }
        return null;
    }

    private void sendThought(SseEmitter emitter, String icon, String text) {
        if (emitter == null) return;
        try {
            String safeIcon = icon.replace("\"", "'");
            String safeText = text.replace("\"", "'");
            String json = "{\"icon\":\"" + safeIcon + "\",\"text\":\"" + safeText + "\"}";
            emitter.send(SseEmitter.event().name("thought").data(json));
        } catch (IOException ignored) {}
    }

    private void sendToolCall(SseEmitter emitter, String name) {
        if (emitter == null) return;
        try {
            String json = "{\"name\":\"" + name + "\"}";
            emitter.send(SseEmitter.event().name("tool_call").data(json));
        } catch (IOException ignored) {}
    }

    private void sendThinkingEnd(SseEmitter emitter, int steps, long ms) {
        if (emitter == null) return;
        try {
            String d = String.format(Locale.US, "%.1f", ms / 1000.0);
            String json = "{\"steps\":" + steps + ",\"duration\":\"" + d + "s\"}";
            emitter.send(SseEmitter.event().name("thinking_end").data(json));
        } catch (IOException ignored) {}
    }

    private boolean isSuccess(String result) {
        return result != null && !result.contains("\"error\"");
    }

    private String describeAction(String toolName) {
        return switch (toolName) {
            case "get_today_health"    -> "查询当日健康数据";
            case "get_weekly_health"   -> "查询本周健康趋势";
            case "get_health_card"     -> "读取健康状态卡";
            case "get_plan_card"       -> "读取行程方案";
            case "search_knowledge"    -> "搜索知识库";
            case "run_command"         -> "执行命令";
            case "open_app"            -> "打开应用";
            case "read_file"           -> "读取文件";
            case "take_screenshot"     -> "截屏";
            default                    -> "调用" + toolName;
        };
    }

    private String describeDone(String toolName) {
        return switch (toolName) {
            case "get_today_health"    -> "已获取健康数据";
            case "get_weekly_health"   -> "已获取周数据趋势";
            case "get_health_card"     -> "已读取健康状态卡";
            case "get_plan_card"       -> "已读取行程方案";
            case "search_knowledge"    -> "已搜索知识库";
            case "run_command"         -> "命令已执行";
            case "open_app"            -> "应用已打开";
            case "read_file"           -> "文件已读取";
            case "take_screenshot"     -> "截屏完成";
            default                    -> toolName + "完成";
        };
    }

    private String describeTool(String toolName) {
        return switch (toolName) {
            case "get_today_health"    -> "查询健康数据";
            case "get_weekly_health"   -> "查询周健康趋势";
            case "get_health_card"     -> "读取健康状态卡";
            case "get_plan_card"       -> "读取行程方案";
            case "search_knowledge"    -> "搜索知识库";
            case "run_command"         -> "执行命令";
            case "open_app"            -> "打开应用";
            case "read_file"           -> "读取文件";
            case "take_screenshot"     -> "截屏";
            default                    -> toolName;
        };
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> buildMessages(String systemPrompt, String userMessage,
                                                     List<LlmMessages.Message> history) {
        List<Map<String, Object>> messages = new ArrayList<>();
        Map<String, Object> sysMsg = new LinkedHashMap<>();
        sysMsg.put("role", "system");
        // 复用主对话的完整 system prompt（人格 + 用户档案 + RAG + 记忆），
        // 避免工具判定阶段丢失上下文
        sysMsg.put("content", (systemPrompt != null && !systemPrompt.isBlank())
                ? systemPrompt
                : "你是一个智能助手。当需要查询数据时，请使用提供的工具。");
        messages.add(sysMsg);
        for (LlmMessages.Message m : history) {
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("role", m.getRole());
            msg.put("content", m.getContent());
            messages.add(msg);
        }
        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);
        messages.add(userMsg);
        return messages;
    }
}
