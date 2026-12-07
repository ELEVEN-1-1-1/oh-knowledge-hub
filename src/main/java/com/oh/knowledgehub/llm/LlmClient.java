package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.config.auth.AesEncryptor;
import com.oh.knowledgehub.entity.LlmConfig;
import com.oh.knowledgehub.mapper.LlmConfigMapper;
import com.oh.knowledgehub.llm.LlmMessages.Message;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LLM 统一客户端 — 支持 Claude 和 DeepSeek (OpenAI 兼容) 双模切换
 *
 * <p>通过 oh.kb.llm-provider 配置切换：
 * <ul>
 *   <li>claude — Anthropic 原生 API</li>
 *   <li>deepseek — OpenAI 兼容格式 (DeepSeek / 通义千问 / 智谱等)</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmClient {

    private final KbProperties kbProperties;
    private final LlmConfigMapper llmConfigMapper;
    private final ObjectMapper objectMapper;
    private WebClient webClient;

    private boolean openAiFormat;

    private String getChatModel() {
        LlmConfig saved = llmConfigMapper.findByUserId(1L);
        if (saved != null && saved.getChatModel() != null && !saved.getChatModel().isBlank()) {
            return saved.getChatModel();
        }
        return openAiFormat ? kbProperties.getDeepseek().getDefaultModel()
                : kbProperties.getClaude().getDefaultModel();
    }

    private String getLightModel() {
        LlmConfig saved = llmConfigMapper.findByUserId(1L);
        if (saved != null && saved.getLightModel() != null && !saved.getLightModel().isBlank()) {
            return saved.getLightModel();
        }
        return openAiFormat ? kbProperties.getDeepseek().getLightModel()
                : kbProperties.getClaude().getLightModel();
    }

    private String getHeavyModel() {
        LlmConfig saved = llmConfigMapper.findByUserId(1L);
        if (saved != null && saved.getHeavyModel() != null && !saved.getHeavyModel().isBlank()) {
            return saved.getHeavyModel();
        }
        return openAiFormat ? kbProperties.getDeepseek().getDefaultModel()
                : kbProperties.getClaude().getDefaultModel();
    }

    @PostConstruct
    void init() {
        reconfigure(kbProperties.getLlmProvider(), "openai", null, null);
    }

    /**
     * 运行时热重载：切换 provider / 更新 API key / 更新 base URL，无需重启
     * @param provider claude / deepseek，null 表示沿用当前
     * @param apiKey 新 key，null 表示沿用当前配置
     * @param baseUrl 新接口地址，null 表示沿用当前配置
     */
    public synchronized void reconfigure(String provider, String apiType, String apiKey, String baseUrl) {
        // 根据 apiType 决定请求格式：openai 系走 DeepSeek 通道，claude/gemini 走各自通道
        this.openAiFormat = "openai".equalsIgnoreCase(apiType) || "openai_response".equalsIgnoreCase(apiType)
                || "codex".equalsIgnoreCase(apiType);

        // 存 apiType 到 properties（用 provider 字段兜底）
        kbProperties.setLlmProvider(provider);

        if (openAiFormat) {
            KbProperties.Deepseek cfg = kbProperties.getDeepseek();
            if (apiKey != null) cfg.setApiKey(apiKey);
            if (baseUrl != null) cfg.setBaseUrl(baseUrl);
            this.webClient = WebClient.builder()
                    .baseUrl(cfg.getBaseUrl())
                    .defaultHeader("Authorization", "Bearer " + cfg.getApiKey())
                    .defaultHeader("Content-Type", "application/json")
                    .build();
            log.info("LLM client reconfigured: DeepSeek (baseUrl={}, chatModel={})", cfg.getBaseUrl(), getChatModel());
        } else {
            KbProperties.Claude cfg = kbProperties.getClaude();
            if (apiKey != null) cfg.setApiKey(apiKey);
            if (baseUrl != null) cfg.setBaseUrl(baseUrl);
            this.webClient = WebClient.builder()
                    .baseUrl(cfg.getBaseUrl())
                    .defaultHeader("x-api-key", cfg.getApiKey())
                    .defaultHeader("anthropic-version", "2023-06-01")
                    .defaultHeader("Content-Type", "application/json")
                    .build();
            log.info("LLM client reconfigured: Claude (baseUrl={}, chatModel={})", cfg.getBaseUrl(), getChatModel());
        }
    }

    // ===================== 同步调用 =====================

    public String chatSync(String systemPrompt, String userMessage) {
        return chatSync(systemPrompt, userMessage, false);
    }

    public String chatSync(String systemPrompt, String userMessage, boolean jsonMode) {
        if (openAiFormat) {
            return deepSeekSync(systemPrompt, userMessage, jsonMode);
        }
        return claudeSync(systemPrompt, userMessage, jsonMode);
    }

    /** 轻量模型同步调用 */
    public String lightChatSync(String systemPrompt, String userMessage) {
        return lightChatSync(systemPrompt, userMessage, false);
    }

    public String lightChatSync(String systemPrompt, String userMessage, boolean jsonMode) {
        if (openAiFormat) {
            KbProperties.Deepseek cfg = kbProperties.getDeepseek();
            Map<String, Object> body = buildOpenAiBody(getLightModel(), systemPrompt, userMessage, jsonMode);
            body.put("max_tokens", 2048);
            return doDeepSeekSync(body);
        }
        // Claude 用 Haiku
        KbProperties.Claude cfg = kbProperties.getClaude();
        LlmMessages.Request req = LlmMessages.Request.builder()
                .model(getLightModel())
                .maxTokens(2048)
                .temperature(cfg.getTemperature())
                .system(systemPrompt)
                .messages(List.of(Message.builder().role("user").content(userMessage).build()))
                .build();
        if (jsonMode) req.setResponseFormat(new LlmMessages.ResponseFormat("json_object"));
        LlmMessages.Response resp = doClaudeSync(req);
        logTokens(resp);
        return resp.getTextContent();
    }

    // ===================== 流式调用 =====================

    /** 流式事件：reasoning=思考过程, content=最终回答 */
    public record StreamEvent(String type, String text) {}

    /** 带思考链的流式对话（DeepSeek V4 reasoning_content） */
    public Flux<StreamEvent> streamChatWithReasoning(String systemPrompt, List<Message> messages) {
        log.info("[PIPELINE]   │   ├─ LlmClient.streamChatWithReasoning() openAiFormat={}", openAiFormat);
        if (openAiFormat) {
            return deepSeekStreamWithReasoning(systemPrompt, messages);
        }
        // Claude 不支持 reasoning_content，退化为普通 stream
        return streamChat(systemPrompt, messages).map(t -> new StreamEvent("content", t));
    }

    /** 默认模型流式对话 */
    public Flux<String> streamChat(String systemPrompt, List<Message> messages) {
        log.info("[PIPELINE]   │   ├─ LlmClient.streamChat() openAiFormat={}", openAiFormat);
        if (openAiFormat) {
            return deepSeekStream(systemPrompt, messages);
        }
        return claudeStream(systemPrompt, messages);
    }

    public Flux<String> streamChat(String systemPrompt, String userMessage) {
        return streamChat(systemPrompt, List.of(Message.builder().role("user").content(userMessage).build()));
    }

    // ===================== Claude 实现 =====================

    private String claudeSync(String systemPrompt, String userMessage, boolean jsonMode) {
        KbProperties.Claude cfg = kbProperties.getClaude();
        LlmMessages.Request req = LlmMessages.Request.builder()
                .model(getChatModel())
                .maxTokens(cfg.getMaxTokens())
                .temperature(cfg.getTemperature())
                .system(systemPrompt)
                .messages(List.of(Message.builder().role("user").content(userMessage).build()))
                .build();
        if (jsonMode) req.setResponseFormat(new LlmMessages.ResponseFormat("json_object"));
        LlmMessages.Response resp = doClaudeSync(req);
        logTokens(resp);
        return resp.getTextContent();
    }

    private LlmMessages.Response doClaudeSync(LlmMessages.Request request) {
        return webClient.post()
                .uri("/v1/messages")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(LlmMessages.Response.class)
                .block(Duration.ofSeconds(120));
    }

    private Flux<String> claudeStream(String systemPrompt, List<Message> messages) {
        KbProperties.Claude cfg = kbProperties.getClaude();
        LlmMessages.Request req = LlmMessages.Request.builder()
                .model(getChatModel())
                .maxTokens(cfg.getMaxTokens())
                .temperature(cfg.getTemperature())
                .system(systemPrompt)
                .messages(messages)
                .build();

        return webClient.post()
                .uri("/v1/messages")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(req)
                .retrieve()
                .bodyToFlux(String.class)
                .filter(data -> !data.isBlank() && !"[DONE]".equals(data))
                .map(data -> {
                    try {
                        LlmMessages.StreamEvent event = objectMapper.readValue(data, LlmMessages.StreamEvent.class);
                        if (event.getDelta() != null && event.getDelta().getTextDelta() != null) {
                            return event.getDelta().getTextDelta().getText();
                        }
                    } catch (Exception ignored) { }
                    return "";
                })
                .filter(text -> !text.isEmpty());
    }

    // ===================== DeepSeek (OpenAI 兼容) 实现 =====================

    private String deepSeekSync(String systemPrompt, String userMessage, boolean jsonMode) {
        KbProperties.Deepseek cfg = kbProperties.getDeepseek();
        Map<String, Object> body = buildOpenAiBody(getChatModel(), systemPrompt, userMessage, jsonMode);
        return doDeepSeekSync(body);
    }

    @SuppressWarnings("unchecked")
    private String doDeepSeekSync(Map<String, Object> body) {
        Map<String, Object> resp = webClient.post()
                .uri("/v1/chat/completions")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .block(Duration.ofSeconds(120));

        if (resp == null) return "";

        // 提取 choices[0].message.content
        List<Map<String, Object>> choices = (List<Map<String, Object>>) resp.get("choices");
        if (choices != null && !choices.isEmpty()) {
            Map<String, Object> msg = (Map<String, Object>) choices.get(0).get("message");
            if (msg != null && msg.get("content") != null) {
                logDeepSeekTokens(resp);
                return (String) msg.get("content");
            }
        }
        return "";
    }

    private Flux<String> deepSeekStream(String systemPrompt, List<Message> messages) {
        KbProperties.Deepseek cfg = kbProperties.getDeepseek();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", getChatModel());
        body.put("max_tokens", cfg.getMaxTokens());
        body.put("temperature", cfg.getTemperature());
        body.put("stream", true);

        // 构建 messages 数组
        List<Map<String, String>> msgs = new ArrayList<>();
        msgs.add(Map.of("role", "system", "content", systemPrompt));
        for (Message m : messages) {
            msgs.add(Map.of("role", m.getRole(), "content", m.getContent()));
        }
        body.put("messages", msgs);

        log.info("[PIPELINE]   │   ├─ deepSeekStream POST {} model={}", cfg.getBaseUrl(), getChatModel());
        return webClient.post()
                .uri("/v1/chat/completions")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(body)
                .retrieve()
                .bodyToFlux(String.class)
                .doOnNext(line -> {
                    if (!line.isBlank()) {
                        log.info("[DEEPSEEK_RAW] {}", line.length() > 200 ? line.substring(0, 200) + "..." : line);
                    }
                })
                .filter(data -> !data.isBlank() && !"[DONE]".equals(data))
                .filter(data -> !data.isEmpty() && !"[DONE]".equals(data))
                .map(data -> {
                    try {
                        Map<String, Object> event = objectMapper.readValue(data, Map.class);
                        List<Map<String, Object>> choices = (List<Map<String, Object>>) event.get("choices");
                        if (choices != null && !choices.isEmpty()) {
                            Map<String, Object> delta = (Map<String, Object>) choices.get(0).get("delta");
                            if (delta != null && delta.get("content") != null) {
                                return (String) delta.get("content");
                            }
                        }
                    } catch (Exception ignored) { }
                    return "";
                })
                .filter(text -> !text.isEmpty());
    }

    private Flux<StreamEvent> deepSeekStreamWithReasoning(String systemPrompt, List<Message> messages) {
        KbProperties.Deepseek cfg = kbProperties.getDeepseek();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", getChatModel());
        body.put("max_tokens", cfg.getMaxTokens());
        // DeepSeek V4 默认开启 thinking，显式传一下确保开启
        body.put("thinking", Map.of("type", "enabled"));
        // thinking 模式下不支持 temperature 等参数
        body.put("stream", true);

        List<Map<String, String>> msgs = new ArrayList<>();
        msgs.add(Map.of("role", "system", "content", systemPrompt));
        for (Message m : messages) {
            msgs.add(Map.of("role", m.getRole(), "content", m.getContent()));
        }
        body.put("messages", msgs);

        log.info("[PIPELINE]   │   ├─ deepSeekStreamWithReasoning POST {} model={}", cfg.getBaseUrl(), getChatModel());
        return webClient.post()
                .uri("/v1/chat/completions")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(body)
                .retrieve()
                .bodyToFlux(String.class)
                .filter(data -> !data.isBlank() && !"[DONE]".equals(data))
                .flatMap(data -> {
                    try {
                        Map<String, Object> event = objectMapper.readValue(data, Map.class);
                        List<Map<String, Object>> choices = (List<Map<String, Object>>) event.get("choices");
                        if (choices == null || choices.isEmpty()) return Flux.empty();
                        Map<String, Object> delta = (Map<String, Object>) choices.get(0).get("delta");
                        if (delta == null) return Flux.empty();

                        List<StreamEvent> events = new ArrayList<>();
                        // reasoning_content 优先于 content
                        Object rc = delta.get("reasoning_content");
                        if (rc != null && rc instanceof String s && !s.isEmpty()) {
                            events.add(new StreamEvent("reasoning", s));
                        }
                        Object ct = delta.get("content");
                        if (ct != null && ct instanceof String s && !s.isEmpty()) {
                            events.add(new StreamEvent("content", s));
                        }
                        return Flux.fromIterable(events);
                    } catch (Exception e) {
                        return Flux.empty();
                    }
                });
    }

    // ===================== Vision =====================

    /**
     * 用轻量模型描述图片（vision API），返回结构化文字描述
     */
    public String describeImage(String base64Image, String mediaType) {
        String systemPrompt = "请用以下格式描述这张图片：\n\n"
                + "概述：一句话概括画面内容\n"
                + "可见文字：逐条列出图中的文字和标签\n"
                + "布局：主要元素的排布关系\n"
                + "数据：如有表格/图表，提取关键数据\n\n"
                + "只输出这四段，不要其他内容。";

        String visionModel = getVisionModelFromConfig();
        if (visionModel != null) {
            boolean isClaude = visionModel.startsWith("claude");
            try {
                WebClient client = getVisionWebClient();
                return isClaude
                        ? describeWithClaude(systemPrompt, base64Image, mediaType, visionModel, client)
                        : describeWithOpenAI(systemPrompt, base64Image, mediaType, visionModel, client);
            } catch (WebClientResponseException e) {
                log.warn("""
            Vision model failed.
            model={}
            status={}
            statusText={}
            headers={}
            body={}
            """,
                        visionModel,
                        e.getStatusCode(),
                        e.getStatusText(),
                        e.getHeaders(),
                        e.getResponseBodyAsString(),
                        e
                );
            } catch (Exception e) {
                log.warn("Vision model {} failed", visionModel, e);
            }
        }

        // 兜底：当前 provider 的 vision 能力
        if (openAiFormat) {
            return describeWithOpenAI(systemPrompt, base64Image, mediaType, getLightModel(), getVisionWebClient());
        }
        return describeWithClaude(systemPrompt, base64Image, mediaType, getLightModel(), getVisionWebClient());
    }

    private String getVisionModelFromConfig() {
        try {
            var config = llmConfigMapper.findByUserId(1L);
            if (config != null && config.getVisionEnabled() != null && config.getVisionEnabled()
                    && config.getVisionModel() != null && !config.getVisionModel().isBlank()) {
                return config.getVisionModel();
            }
        } catch (Exception e) { /* ignore */ }
        return null;
    }

    /** 获取视觉模型专用的 WebClient（独立 API key），没有则回退到主 WebClient */
    private WebClient getVisionWebClient() {
        try {
            var config = llmConfigMapper.findByUserId(1L);
            if (config != null && config.getVisionApiKeyEncrypted() != null) {
                String key = AesEncryptor.decrypt(config.getVisionApiKeyEncrypted());
                String url = config.getVisionBaseUrl() != null ? config.getVisionBaseUrl()
                        : kbProperties.getDeepseek().getBaseUrl();
                return WebClient.builder()
                        .baseUrl(url)
                        .defaultHeader("Authorization", "Bearer " + key)
                        .defaultHeader("Content-Type", "application/json")
                        .build();
            }
        } catch (Exception e) { /* ignore */ }
        return this.webClient;
    }

    private String describeWithClaude(String prompt, String base64, String mediaType, String model, WebClient client) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("model", model);
        body.put("system", prompt);
        body.put("max_tokens", 512);
        body.put("messages", List.of(Map.of("role", "user", "content", List.of(
                Map.of("type", "image", "source", Map.of(
                        "type", "base64", "media_type", mediaType, "data", base64))
        ))));

        var resp = client.post()
                .uri("/v1/messages")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .block(java.time.Duration.ofSeconds(30));

        if (resp == null) return "（图片描述为空）";
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> content = (List<Map<String, Object>>) resp.get("content");
        if (content == null || content.isEmpty()) return "（图片描述为空）";
        return (String) content.get(0).getOrDefault("text", "（无法解析描述）");
    }

    private String describeWithOpenAI(String prompt, String base64, String mediaType, String model, WebClient client) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", 1024);
        body.put("messages", List.of(Map.of("role", "user", "content", List.of(
                Map.of("type", "text", "text", prompt),
                Map.of("type", "image_url", "image_url",
                        Map.of("url", "data:" + mediaType + ";base64," + base64))
        ))));

        var resp = client.post()
                .uri("/v1/chat/completions")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .block(java.time.Duration.ofSeconds(30));

        if (resp == null) return "（图片描述为空）";
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> choices = (List<Map<String, Object>>) resp.get("choices");
        if (choices == null || choices.isEmpty()) return "（图片描述为空）";
        Map<String, Object> msg = (Map<String, Object>) choices.get(0).get("message");
        return (String) msg.getOrDefault("content", "（无法解析描述）");
    }

    // ===================== 工具方法 =====================

    private Map<String, Object> buildOpenAiBody(String model, String systemPrompt,
                                                 String userMessage, boolean jsonMode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", 8192);
        body.put("temperature", 0.3);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", userMessage));
        body.put("messages", messages);

        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        return body;
    }

    @SuppressWarnings("unchecked")
    private void logDeepSeekTokens(Map<String, Object> resp) {
        Map<String, Object> usage = (Map<String, Object>) resp.get("usage");
        if (usage != null) {
            log.debug("DeepSeek tokens: in={}, out={}",
                    usage.getOrDefault("prompt_tokens", "?"),
                    usage.getOrDefault("completion_tokens", "?"));
        }
    }

    private void logTokens(LlmMessages.Response resp) {
        if (resp != null && resp.getUsage() != null) {
            log.debug("Claude tokens: in={}, out={}",
                    resp.getUsage().getInputTokens(), resp.getUsage().getOutputTokens());
        }
    }

    /**
     * 工具调用请求（非流式）。在请求体中带上 tools 列表。
     */
    @SuppressWarnings("unchecked")
    public String chatWithTools(List<Map<String, Object>> messages,
                                List<ToolDefinition> tools) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", getChatModel());
        body.put("max_tokens", 4096);
        body.put("temperature", 0.3);
        body.put("messages", messages);
        body.put("tool_choice", "auto");

        List<Map<String, Object>> toolDefs = new ArrayList<>();
        for (ToolDefinition td : tools) {
            Map<String, Object> def = new LinkedHashMap<>();
            def.put("type", "function");
            Map<String, Object> func = new LinkedHashMap<>();
            func.put("name", td.name());
            func.put("description", td.description());
            func.put("parameters", td.parameters());
            def.put("function", func);
            toolDefs.add(def);
        }
        body.put("tools", toolDefs);

        try {
            Map<String, Object> resp = webClient.post()
                    .uri("/v1/chat/completions")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(java.time.Duration.ofSeconds(60));

            if (resp == null) return null;
            return objectMapper.writeValueAsString(resp);
        } catch (Exception e) {
            log.warn("[LlmClient] chatWithTools 失败: {}", e.getMessage());
            return null;
        }
    }
}
