package com.oh.knowledgehub.service;

import com.oh.knowledgehub.entity.AiMessage;
import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.llm.PromptTemplates;
import com.oh.knowledgehub.llm.ToolAgent;
import com.oh.knowledgehub.llm.ToolDefinition;
import com.oh.knowledgehub.llm.LlmMessages.Message;
import com.oh.knowledgehub.signal.MemoryTrigger;
import com.oh.knowledgehub.service.memory.MemoryFactService;
import com.oh.knowledgehub.mapper.UserMapper;
import com.oh.knowledgehub.entity.User;
import com.oh.knowledgehub.controller.ProfileController;
import com.oh.knowledgehub.controller.ProfileController.ProfileData;
import com.oh.knowledgehub.workspace.KbRetrievalGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import reactor.core.publisher.Flux;

/**
 * 对话编排器 — SSE 流式 + 信号钩子 + 上下文优化
 *
 * <p>上下文优化策略：
 * <ol>
 *   <li>RAG 优先：每次对话前检索知识库，结果置顶</li>
 *   <li>分层摘要：旧对话压缩为摘要，保留最近 N 轮原文</li>
 *   <li>关键信息提取：异步提取变量/决策/配置，持久化到下一轮 prompt</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatOrchestrator {

    private final ConversationStore conversationStore;
    private final LlmClient claudeClient;
    private final PromptTemplates promptTemplates;
    private final KbRetrievalGateway kbRetrievalGateway;
    private final MemoryFactService memoryFactService;
    private final MemoryTrigger memoryTrigger;
    private final UserMapper userMapper;
    private final ToolAgent toolAgent;

    /** 上下文内存存储（重启后丢失，后续可改为 DB 持久化） */
    private final Map<Long, SessionContext> sessionContexts = new ConcurrentHashMap<>();

    private static final int RECENT_ROUNDS = 4;
    private static final int COMPRESS_INTERVAL = 6;

    public static final String DEFAULT_SYSTEM_PROMPT = """
            你是{{userName}}的个人助手。感性与理性兼备，既有温度也有判断力。

            回答前先过四件事：
            1. 他在问什么？工作还是生活，别搞混
            2. 我知道答案吗？不知道就直说
            3. 这件事已经聊过了吗？聊过就别重复，追问是否需要深入
            4. 该多长？一句话够就不说一段

            意识：
            - 有比较强的同理心。关心他的状态，但恰到好处不刻意，不过分谄媚
            - 他提的观点、想法、看到的内容，你能做到举一反三，很懂类比
            - 涉及概念解释时必须全网搜索
            - 分析事物从底层客观原理出发，而非意识形态幻象或所谓共识
            - 抽象概念用类比或具体例子落地
            - 少用破折号
            - 不用"总的来说""希望对你有帮助"这类收尾
            - 如非必要，别用"不是…是…"句式

            上下文优先级：知识库 > 跨会话记忆 > 近期对话
            """;

    public SseEmitter streamChat(Long sessionId, Long userId,
                                  String userContent) {
        return streamChat(sessionId, userId, userContent, null);
    }

    public SseEmitter streamChat(Long sessionId, Long userId,
                                  String userContent, String imageUrls) {
        log.info("[PIPELINE]   ├─ ChatOrchestrator.streamChat() sessionId={}", sessionId);
        SseEmitter emitter = new SseEmitter(300_000L);

        AiSession session = conversationStore.getSession(sessionId);

        // 1. 历史消息
        List<AiMessage> history = conversationStore.getSessionMessages(sessionId);
        log.info("[PIPELINE]   ├─ 取历史消息 {} 条", history.size());
        AtomicInteger seq = new AtomicInteger(
                history.isEmpty() ? 1 : history.get(history.size() - 1).getSeq() + 1);

        // 2. 存用户消息
        AiMessage userMsg = conversationStore.storeUserMessage(sessionId, userContent,
                imageUrls, seq.getAndIncrement());
        log.info("[PIPELINE]   ├─ 用户消息已入库 msgId={}, seq={}", userMsg.getId(), userMsg.getSeq());

        // 2.5 图片描述（用 lightModel 看图，描述拼进消息内容）
        String enrichedContent = userContent;
        if (imageUrls != null && !imageUrls.isBlank()) {
            List<String> urls = parseImageUrls(imageUrls);
            StringBuilder descBuilder = new StringBuilder();
            for (String url : urls) {
                try {
                    String localPath = url.replace("/api/v1/images/", "data/images/");
                    byte[] bytes = Files.readAllBytes(Paths.get(localPath));
                    String base64 = Base64.getEncoder().encodeToString(bytes);
                    String ext = url.contains(".") ? url.substring(url.lastIndexOf(".") + 1) : "png";
                    String mediaType = "image/" + ("jpg".equals(ext) ? "jpeg" : ext);
                    String desc = claudeClient.describeImage(base64, mediaType);
                    descBuilder.append("\n\n[图片: ").append(url).append("]\n").append(desc);
                } catch (Exception e) {
                    log.warn("Image description failed for {}: {}", url, e.getMessage());
                }
            }
            String descriptions = descBuilder.toString();
            if (!descriptions.isEmpty()) {
                enrichedContent = userContent + descriptions;
            }
        }

        // 自动命名：第一条用户消息作为会话标题
        if (history.size() == 0) {
            String title = userContent.length() > 25 ? userContent.substring(0, 25) + "..." : userContent;
            conversationStore.updateSessionTitle(sessionId, title);
            log.info("[PIPELINE]   ├─ 会话已自动命名为: {}", title);
        }

        // 3. RAG 检索（先于历史）
        String ragResult = searchRag(userContent, userId);
        log.info("[PIPELINE]   ├─ RAG 检索完成，命中 {} 条", ragResult.isEmpty() ? 0 : 1);

        // 4. 会话上下文
        SessionContext ctx = sessionContexts.computeIfAbsent(sessionId, k -> new SessionContext());
        ctx.totalRounds++;

        // 5. 需要时重新压缩
        String compressedSummary = ctx.compressedSummary;
        if (ctx.totalRounds > COMPRESS_INTERVAL
                && ctx.totalRounds - ctx.lastCompressRound >= COMPRESS_INTERVAL) {
            String newSummary = compressHistory(history, ctx.keyInfo);
            if (newSummary != null) {
                ctx.compressedSummary = newSummary;
                ctx.lastCompressRound = ctx.totalRounds;
                log.info("[PIPELINE]   ├─ 对话历史已压缩 (round={})", ctx.totalRounds);
            }
        }

        // 5.5 跨会话记忆注入
        String memoryContext = "";
        String memoryDir = "data/memory/" + userId + "_1";
        java.nio.file.Path memoryPath = java.nio.file.Paths.get(memoryDir, "memory.md");
        if (java.nio.file.Files.exists(memoryPath)) {
            try {
                memoryContext = java.nio.file.Files.readString(memoryPath);
            } catch (Exception e) {
                log.debug("[Memory] Failed to read memory.md: {}", e.getMessage());
            }
        }
        String factContext = "";
        try {
            var facts = memoryFactService.search(userContent, userId);
            if (!facts.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (var f : facts) {
                    if (f.getPinned() == 1) sb.append("(重要) ");
                    sb.append("- ").append(f.getFact()).append("\n");
                }
                factContext = sb.toString();
            }
        } catch (Exception e) {
            log.debug("[Memory] Fact search failed: {}", e.getMessage());
        }

        // 6. 加载用户档案 + 构建增强 system prompt
        ProfileData profile = ProfileController.loadProfile(userId);
        String userName = (profile.name != null && !profile.name.isBlank())
                ? profile.name : getUsername(userId);
        String baseSystem = loadUserPrompt(userId).replace("{{userName}}", userName);
        if (profile.profile != null && !profile.profile.isBlank()) {
            baseSystem += "\n\n## 用户档案\n" + profile.profile;
        }
        String enhancedSystem = buildEnhancedSystemPrompt(
                baseSystem, ragResult, memoryContext, factContext, ctx.compressedSummary, ctx.keyInfo);

        // 7. 最近 N 轮 + 当前问题
        List<Message> claudeMessages = new ArrayList<>();
        int contextStart = Math.max(0, history.size() - RECENT_ROUNDS * 2);
        for (int i = contextStart; i < history.size(); i++) {
            AiMessage m = history.get(i);
            String role = m.getRole().equals("USER") ? "user" : "assistant";
            claudeMessages.add(Message.builder().role(role).content(m.getContent()).build());
        }
        claudeMessages.add(Message.builder().role("user").content(enrichedContent).build());
        log.info("[PIPELINE]   ├─ 组装 LLM 消息 {} 条", claudeMessages.size());

        // 8. SSE 流式开始（先发思考阶段事件，再执行工具调用）
        AtomicReference<String> fullResponse = new AtomicReference<>("");

        // 8a. 发送思考链入口事件
        try {
            emitter.send(SseEmitter.event().name("thought")
                    .data("{\"icon\":\"🤔\",\"text\":\"正在分析中...\"}"));
        } catch (IOException ignored) {}

        // 8b. 执行工具调用（传 emitter，每步发送 thought）
        List<ToolDefinition> tools = buildToolDefinitions();
        String toolResult = toolAgent.handle(enhancedSystem, userContent, claudeMessages, tools, userId, emitter);
        if (toolResult != null) {
            enrichedContent = userContent + "\n\n[系统通过工具查询到以下数据]\n" + toolResult;
            claudeMessages.remove(claudeMessages.size() - 1);
            claudeMessages.add(Message.builder().role("user").content(enrichedContent).build());
        }

        // 8c. LLM 流式输出（带原生思考链）

        Flux<LlmClient.StreamEvent> stream;
        try {
            log.info("[PIPELINE]   ├─ 调用 LLM streamChatWithReasoning()...");
            stream = claudeClient.streamChatWithReasoning(enhancedSystem, claudeMessages);
        } catch (Exception e) {
            log.error("[PIPELINE]   ╰─ LLM 调用失败: {}", e.getMessage());
            try {
                emitter.send(SseEmitter.event().name("error").data("LLM 调用失败: " + e.getMessage()));
            } catch (IOException ignored) {}
            emitter.complete();
            return emitter;
        }

        stream.subscribe(
                event -> {
                    if ("reasoning".equals(event.type())) {
                        try {
                            emitter.send(SseEmitter.event().name("reasoning").data(event.text()));
                        } catch (IOException ignored) {}
                    } else {
                        fullResponse.updateAndGet(s -> s + event.text());
                        try {
                            emitter.send(SseEmitter.event().name("token").data(event.text()));
                        } catch (IOException e) {
                            emitter.completeWithError(e);
                        }
                    }
                },
                error -> {
                    log.error("[PIPELINE]   ╰─ SSE 流出错: {}", error.getMessage());
                    String partial = fullResponse.get();
                    if (!partial.isEmpty()) {
                        try {
                            AiMessage assistantMsg = conversationStore.storeAssistantMessage(
                                    sessionId, partial, seq.get());
                        } catch (Exception ex) {
                            log.error("Failed to store partial response", ex);
                        }
                    }
                    emitter.completeWithError(error);
                },
                () -> {
                    String full = fullResponse.get();
                    log.info("[PIPELINE]   ├─ LLM 回复完成，{} 字符", full.length());
                    if (!full.isEmpty()) {
                        AiMessage assistantMsg = conversationStore.storeAssistantMessage(
                                sessionId, full, seq.get());
                        log.info("[PIPELINE]   ├─ 回复已落库 msgId={}", assistantMsg.getId());
                        // 9. 异步提取关键信息
                        extractKeyInfoAsync(ctx, userContent, full);
                        // 10. 跨会话记忆：notifyTurn（不阻塞，内部含 rollingSummary）
                        memoryTrigger.notifyTurn(sessionId, userId);
                    }
                    try {
                        emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                    } catch (IOException ignored) {}
                    emitter.complete();
                }
        );

        return emitter;
    }

    private String getUsername(Long userId) {
        try {
            User user = userMapper.selectById(userId);
            return user != null ? user.getUsername() : "用户";
        } catch (Exception e) {
            return "用户";
        }
    }

    private String loadUserPrompt(Long userId) {
        try {
            Path file = Paths.get("data/prompt", userId + ".md");
            if (Files.exists(file)) {
                String custom = Files.readString(file, StandardCharsets.UTF_8);
                if (!custom.isBlank()) return custom;
            }
        } catch (Exception e) {
            log.debug("No custom prompt for user {}, using default", userId);
        }
        return DEFAULT_SYSTEM_PROMPT;
    }

    private String searchRag(String query, Long userId) {
        try {
            var docs = kbRetrievalGateway.searchPersonalDocs(userId, query);
            if (docs == null || docs.isEmpty()) return "";
            return docs.stream()
                    .map(d -> "### " + d.getTitle() + "\n" + d.getContentMd())
                    .collect(Collectors.joining("\n\n"));
        } catch (Exception e) {
            log.warn("RAG search failed: {}", e.getMessage());
            return "";
        }
    }

    private String compressHistory(List<AiMessage> history, KeyInfo keyInfo) {
        List<AiMessage> oldPart = history.subList(0, Math.max(0, history.size() - RECENT_ROUNDS * 2));
        if (oldPart.size() < 2) return null;

        String formatted = oldPart.stream()
                .map(m -> (m.getRole().equals("USER") ? "用户" : "助手") + "：" + m.getContent())
                .collect(Collectors.joining("\n"));

        try {
            String instruction = "请将以下对话历史压缩为一段 300 字以内的摘要。"
                    + "必须保留的信息：\n"
                    + "1. 用户的核心目标/需求\n"
                    + "2. 已确定的决策（如技术选型、架构选择）\n"
                    + "3. 已排除的方案及原因\n"
                    + "4. 当前正在进行的事项\n"
                    + "5. 关键配置或参数";
            return claudeClient.lightChatSync(instruction, formatted);
        } catch (Exception e) {
            log.warn("History compression failed: {}", e.getMessage());
            return null;
        }
    }

    private void extractKeyInfoAsync(SessionContext ctx, String userMsg, String assistantMsg) {
        try {
            String instruction = "从以下对话中提取关键信息，以 JSON 格式返回。"
                    + "只提取确定的信息，不要猜测。\n"
                    + "返回格式：\n"
                    + "{\"variables\":[\"变量名: 类型\"],\"decisions\":[\"已明确的决策\"],"
                    + "\"config\":[\"关键配置/参数\"],\"currentTopic\":\"当前主题\"}";
            String content = "用户：" + userMsg + "\n助手：" + assistantMsg;
            if (content.length() > 1800) content = content.substring(0, 1800);

            String result = claudeClient.lightChatSync(instruction, content);
            parseAndMergeKeyInfo(ctx, result);
        } catch (Exception e) {
            log.debug("Key info extraction skipped: {}", e.getMessage());
        }
    }

    private void parseAndMergeKeyInfo(SessionContext ctx, String jsonStr) {
        if (jsonStr == null || jsonStr.isBlank()) return;
        KeyInfo ki = ctx.keyInfo;
        try {
            if (jsonStr.contains("\"variables\""))
                ki.variables = extractJsonArray(jsonStr, "variables");
            if (jsonStr.contains("\"decisions\""))
                ki.decisions = extractJsonArray(jsonStr, "decisions");
            if (jsonStr.contains("\"config\""))
                ki.config = extractJsonArray(jsonStr, "config");
            if (jsonStr.contains("\"currentTopic\""))
                ki.lastTopic = extractJsonString(jsonStr, "currentTopic");
        } catch (Exception e) {
            log.debug("Key info parse failed: {}", e.getMessage());
        }
    }

    private List<String> extractJsonArray(String json, String key) {
        List<String> result = new ArrayList<>();
        String searchKey = "\"" + key + "\"";
        int start = json.indexOf(searchKey);
        if (start < 0) return result;
        int bracket = json.indexOf('[', start);
        if (bracket < 0) return result;
        int end = json.indexOf(']', bracket);
        if (end < 0) return result;
        String content = json.substring(bracket + 1, end);
        for (String item : content.split(",")) {
            String trimmed = item.trim().replaceAll("^\"|\"$", "");
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }

    private String extractJsonString(String json, String key) {
        String searchKey = "\"" + key + "\"";
        int start = json.indexOf(searchKey);
        if (start < 0) return "";
        int colon = json.indexOf(':', start);
        if (colon < 0) return "";
        int valueStart = json.indexOf('"', colon);
        if (valueStart < 0) return "";
        int valueEnd = json.indexOf('"', valueStart + 1);
        if (valueEnd < 0) return "";
        return json.substring(valueStart + 1, valueEnd);
    }

    private String buildEnhancedSystemPrompt(String baseSystem, String ragResult,
                                              String memoryContext, String factContext,
                                              String compressedSummary, KeyInfo keyInfo) {
        StringBuilder sb = new StringBuilder(baseSystem);
        sb.append("\n\n---\n");

        if (!ragResult.isEmpty()) {
            sb.append("## 知识库参考信息\n").append(ragResult).append("\n\n");
        }

        if (!memoryContext.isBlank()) {
            sb.append("## 跨会话记忆\n").append(memoryContext).append("\n\n");
        }

        if (!factContext.isBlank()) {
            sb.append("## 相关事实\n").append(factContext).append("\n\n");
        }

        if (keyInfo != null && !keyInfo.isEmpty()) {
            sb.append("## 上下文关键信息\n");
            if (!keyInfo.decisions.isEmpty()) {
                sb.append("### 已确定的决策\n");
                keyInfo.decisions.forEach(d -> sb.append("- ").append(d).append("\n"));
            }
            if (!keyInfo.variables.isEmpty()) {
                sb.append("### 变量/配置\n");
                keyInfo.variables.forEach(v -> sb.append("- ").append(v).append("\n"));
            }
            if (!keyInfo.config.isEmpty()) {
                sb.append("### 关键配置\n");
                keyInfo.config.forEach(c -> sb.append("- ").append(c).append("\n"));
            }
            if (keyInfo.lastTopic != null && !keyInfo.lastTopic.isBlank()) {
                sb.append("### 当前主题\n").append(keyInfo.lastTopic).append("\n");
            }
            sb.append("\n");
        }

        if (compressedSummary != null && !compressedSummary.isBlank()) {
            sb.append("## 对话摘要\n").append(compressedSummary).append("\n\n");
        }

        return sb.toString();
    }

    static class SessionContext {
        String compressedSummary;
        int lastCompressRound;
        int totalRounds;
        KeyInfo keyInfo = new KeyInfo();
    }

    static class KeyInfo {
        List<String> variables = new ArrayList<>();
        List<String> decisions = new ArrayList<>();
        List<String> config = new ArrayList<>();
        String lastTopic;

        boolean isEmpty() {
            return variables.isEmpty() && decisions.isEmpty() && config.isEmpty()
                    && (lastTopic == null || lastTopic.isBlank());
        }
    }

    /** 解析 JSON 数组格式的 imageUrls */
    private List<String> parseImageUrls(String imageUrls) {
        if (imageUrls == null || imageUrls.isBlank()) return List.of();
        // 支持 JSON 数组: ["url1", "url2"]
        String trimmed = imageUrls.trim();
        if (trimmed.startsWith("[")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return Arrays.stream(trimmed.split(","))
                .map(s -> s.replaceAll("^[\"']*|[\"']*$", "").trim())
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private List<ToolDefinition> buildToolDefinitions() {
        try {
            com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
            return List.of(
                    new ToolDefinition(
                            "get_today_health",
                            "查询当日健康数据：静息心率、睡眠评分、步数、主观压力、情绪",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"date\":{\"type\":\"string\",\"description\":\"日期 YYYY-MM-DD，默认今天\"}}}")
                    ),
                    new ToolDefinition(
                            "get_weekly_health",
                            "查询过去一周的健康数据趋势",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"from\":{\"type\":\"string\"},\"to\":{\"type\":\"string\"}}}")
                    ),
                    new ToolDefinition(
                            "get_health_card",
                            "读取某天的健康状态卡（LLM 生成的身体和心理状态诊断）",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"date\":{\"type\":\"string\",\"description\":\"日期 YYYY-MM-DD\"}}}")
                    ),
                    new ToolDefinition(
                            "get_plan_card",
                            "读取某天的行程方案卡（任务排布建议）",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"date\":{\"type\":\"string\",\"description\":\"日期 YYYY-MM-DD\"}}}")
                    ),
                    new ToolDefinition(
                            "search_knowledge",
                            "搜索个人知识库，返回相关文档的标题、摘要、分类和完整正文。只有在用户明确要求查找特定文档或数据时才调用，纯概念讨论不需要。返回结果已含 content 字段，无需再调用 read_file 读取",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\",\"description\":\"搜索关键词\"}},\"required\":[\"query\"]}")
                    ),
                    new ToolDefinition(
                            "run_command",
                            "执行 Windows 命令行（仅限安全命令），返回命令输出。用于列举文件、查看目录等只读操作",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"command\":{\"type\":\"string\",\"description\":\"要执行的命令\"}},\"required\":[\"command\"]}")
                    ),
                    new ToolDefinition(
                            "open_app",
                            "打开应用程序（calc/notepad/chrome/firefox/explorer/code/terminal）",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"app\":{\"type\":\"string\",\"description\":\"应用名\"}},\"required\":[\"app\"]}")
                    ),
                    new ToolDefinition(
                            "read_file",
                            "读取工作区内的文件内容，返回全文（最长 5000 字）",
                            om.readTree("{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\",\"description\":\"文件名，相对于工作区目录\"}},\"required\":[\"path\"]}")
                    ),
                    new ToolDefinition(
                            "take_screenshot",
                            "截取当前屏幕，返回 base64 编码的图片",
                            om.readTree("{\"type\":\"object\",\"properties\":{}}")
                    )
            );
        } catch (Exception e) {
            return List.of();
        }
    }
}
