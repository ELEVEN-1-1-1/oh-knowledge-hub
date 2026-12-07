package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.config.auth.AesEncryptor;
import com.oh.knowledgehub.entity.LlmConfig;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.LlmConfigMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/config")
@RequiredArgsConstructor
@Tag(name = "系统设置", description = "LLM 配置管理")
public class ConfigController {

    private final KbProperties kbProperties;
    private final LlmClient claudeClient;
    private final LlmConfigMapper llmConfigMapper;
    private final com.oh.knowledgehub.service.health.IntervalsIcuSyncService intervalsSyncService;
    private final com.oh.knowledgehub.signal.MemoryTrigger memoryTrigger;

    private Long getCurrentUserId() {
        try {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Long) {
                return (Long) auth.getPrincipal();
            }
        } catch (Exception ignored) {}
        return 1L;
    }

    @Operation(summary = "获取 LLM 配置状态（内存）")
    @GetMapping("/llm")
    public Result<?> getLlmConfig() {
        return Result.ok(buildConfigMap());
    }

    @Operation(summary = "获取可用模型列表")
    @PostMapping("/llm/models")
    public Result<?> fetchModels(@RequestBody Map<String, String> body) {
        String baseUrl = body.get("baseUrl");
        String apiKey = body.get("apiKey");
        if (baseUrl == null || baseUrl.isBlank()) {
            return Result.badRequest("baseUrl 不能为空");
        }
        // 如果前端没传 apiKey（密码框未重新输入），从数据库取已存的 key
        if (apiKey == null || apiKey.isBlank()) {
            Long userId = getCurrentUserId();
            LlmConfig saved = llmConfigMapper.findByUserId(userId);
            if (saved != null && saved.getApiKeyEncrypted() != null) {
                apiKey = AesEncryptor.decrypt(saved.getApiKeyEncrypted());
            }
        }
        if (apiKey == null || apiKey.isBlank()) {
            return Result.badRequest("apiKey 不能为空，请先保存配置");
        }
        try {
            RestTemplate rt = new RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(apiKey);
            String url = baseUrl.replaceAll("/$", "") + "/v1/models";
            ResponseEntity<Map> resp = rt.exchange(url, HttpMethod.GET,
                    new HttpEntity<>(headers), Map.class);
            if (resp.getStatusCode() == HttpStatus.OK && resp.getBody() != null) {
                @SuppressWarnings("unchecked")
                java.util.List<Map<String, Object>> data = (java.util.List<Map<String, Object>>) resp.getBody().get("data");
                if (data != null) {
                    java.util.List<String> models = data.stream()
                            .map(m -> (String) m.get("id"))
                            .filter(id -> id != null && !id.isBlank())
                            .toList();
                    return Result.ok(Map.of("models", models));
                }
            }
            return Result.fail("无法获取模型列表");
        } catch (Exception e) {
            log.warn("Failed to fetch models from {}: {}", baseUrl, e.getMessage());
            return Result.fail("获取模型列表失败: " + e.getMessage());
        }
    }

    @Operation(summary = "获取持久化的 LLM 配置（解密后）")
    @GetMapping("/llm/persisted")
    public Result<?> getPersistedConfig() {
        Long userId = getCurrentUserId();
        LlmConfig saved = llmConfigMapper.findByUserId(userId);
        if (saved == null) {
            return Result.ok(Map.of("hasPersisted", false));
        }
        Map<String, Object> result = new HashMap<>();
        result.put("hasPersisted", true);
        result.put("provider", saved.getProvider());
        result.put("hasApiKey", saved.getApiKeyEncrypted() != null && !saved.getApiKeyEncrypted().isBlank());
        result.put("baseUrl", saved.getBaseUrl());
        result.put("chatModel", saved.getChatModel());
        result.put("lightModel", saved.getLightModel());
        result.put("heavyModel", saved.getHeavyModel());
        result.put("visionModel", saved.getVisionModel());
        result.put("visionEnabled", saved.getVisionEnabled());
        result.put("hasVisionApiKey", saved.getVisionApiKeyEncrypted() != null
                && !saved.getVisionApiKeyEncrypted().isBlank());
        result.put("visionBaseUrl", saved.getVisionBaseUrl());
        result.put("imageGenModel", saved.getImageGenModel());
        result.put("imageGenEnabled", saved.getImageGenEnabled());
        result.put("voiceModel", saved.getVoiceModel());
        result.put("voiceEnabled", saved.getVoiceEnabled());
        result.put("videoModel", saved.getVideoModel());
        result.put("videoEnabled", saved.getVideoEnabled());
        result.put("apiType", saved.getApiType());
        return Result.ok(result);
    }

    @Operation(summary = "更新 LLM 配置（内存 + 持久化）")
    @PostMapping("/llm")
    public Result<?> updateLlmConfig(@RequestBody Map<String, Object> body) {
        String provider = (String) body.getOrDefault("provider", "openai");
        String apiType = (String) body.getOrDefault("apiType", "openai");
        String apiKey = (String) body.get("apiKey");
        String baseUrl = (String) body.get("baseUrl");
        String chatModel = (String) body.getOrDefault("chatModel", "");
        String visionModel = (String) body.getOrDefault("visionModel", "");
        Boolean visionEnabled = body.containsKey("visionEnabled") ? (Boolean) body.get("visionEnabled") : false;
        String imageGenModel = (String) body.getOrDefault("imageGenModel", "");
        Boolean imageGenEnabled = body.containsKey("imageGenEnabled") ? (Boolean) body.get("imageGenEnabled") : false;
        String voiceModel = (String) body.getOrDefault("voiceModel", "");
        Boolean voiceEnabled = body.containsKey("voiceEnabled") ? (Boolean) body.get("voiceEnabled") : false;
        String videoModel = (String) body.getOrDefault("videoModel", "");
        Boolean videoEnabled = body.containsKey("videoEnabled") ? (Boolean) body.get("videoEnabled") : false;

        if (apiKey == null || apiKey.isBlank()) {
            return Result.badRequest("apiKey 不能为空");
        }

        // 热重载
        kbProperties.setLlmProvider(provider);
        claudeClient.reconfigure(provider, apiType, apiKey, baseUrl);

        // 持久化到数据库
        Long userId = getCurrentUserId();
        LlmConfig config = llmConfigMapper.findByUserId(userId);
        if (config == null) {
            config = new LlmConfig();
            config.setUserId(userId);
        }
        config.setProvider(provider);
        config.setApiType(apiType);
        config.setApiKeyEncrypted(AesEncryptor.encrypt(apiKey));
        config.setBaseUrl(baseUrl);
        config.setChatModel(chatModel);
        config.setVisionModel(visionModel);
        config.setVisionEnabled(visionEnabled);
        if (body.containsKey("visionApiKey")) {
            String vKey = (String) body.get("visionApiKey");
            if (vKey != null && !vKey.isBlank()) {
                config.setVisionApiKeyEncrypted(AesEncryptor.encrypt(vKey));
            }
        }
        if (body.containsKey("visionBaseUrl")) {
            config.setVisionBaseUrl((String) body.get("visionBaseUrl"));
        }
        config.setImageGenModel(imageGenModel);
        config.setImageGenEnabled(imageGenEnabled);
        config.setVoiceModel(voiceModel);
        config.setVoiceEnabled(voiceEnabled);
        config.setVideoModel(videoModel);
        config.setVideoEnabled(videoEnabled);
        if (config.getId() == null) {
            llmConfigMapper.insert(config);
        } else {
            llmConfigMapper.updateById(config);
        }

        log.info("LLM config persisted for user {}", userId);

        Map<String, Object> result = new HashMap<>();
        result.put("provider", provider);
        result.put("message", "配置已保存，下次登录自动加载");
        return Result.ok(result);
    }

    private Map<String, Object> buildConfigMap() {
        Map<String, Object> result = new HashMap<>();
        Long userId = getCurrentUserId();
        LlmConfig saved = llmConfigMapper.findByUserId(userId);

        String provider = saved != null ? saved.getProvider() : kbProperties.getLlmProvider();
        result.put("provider", provider);
        result.put("hasKey", saved != null && saved.getApiKeyEncrypted() != null);
        result.put("baseUrl", saved != null ? saved.getBaseUrl() : "");
        result.put("chatModel", saved != null ? saved.getChatModel() : "");
        result.put("lightModel", saved != null ? saved.getLightModel() : "");
        result.put("heavyModel", saved != null ? saved.getHeavyModel() : "");
        result.put("visionModel", saved != null ? saved.getVisionModel() : "");
        result.put("visionEnabled", saved != null && saved.getVisionEnabled() != null ? saved.getVisionEnabled() : false);
        result.put("hasVisionApiKey", saved != null && saved.getVisionApiKeyEncrypted() != null
                && !saved.getVisionApiKeyEncrypted().isBlank());
        result.put("imageGenModel", saved != null ? saved.getImageGenModel() : "");
        result.put("imageGenEnabled", saved != null && saved.getImageGenEnabled() != null ? saved.getImageGenEnabled() : false);
        result.put("voiceModel", saved != null ? saved.getVoiceModel() : "");
        result.put("voiceEnabled", saved != null && saved.getVoiceEnabled() != null ? saved.getVoiceEnabled() : false);
        result.put("videoModel", saved != null ? saved.getVideoModel() : "");
        result.put("videoEnabled", saved != null && saved.getVideoEnabled() != null ? saved.getVideoEnabled() : false);
        result.put("apiType", saved != null ? saved.getApiType() : "openai");
        return result;
    }

    private String maskKey(String key) {
        if (key == null || key.length() < 8) return "****";
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    // ==================== 健康数据配置 ====================

    @Operation(summary = "获取健康数据同步配置")
    @GetMapping("/health")
    public Result<?> getHealthConfig() {
        KbProperties.Health cfg = kbProperties.getHealth();
        Map<String, Object> result = new HashMap<>();
        result.put("hasIntervalsKey", cfg.getIntervalsApiKey() != null && !cfg.getIntervalsApiKey().isBlank());
        result.put("syncCron", cfg.getSyncCron());
        return Result.ok(result);
    }

    @Operation(summary = "更新健康数据同步配置")
    @PutMapping("/health")
    public Result<?> updateHealthConfig(@RequestBody Map<String, String> body) {
        KbProperties.Health cfg = kbProperties.getHealth();
        if (body.containsKey("intervalsApiKey")) cfg.setIntervalsApiKey(body.get("intervalsApiKey"));
        if (body.containsKey("syncCron")) cfg.setSyncCron(body.get("syncCron"));
        log.info("Health config updated");
        return Result.ok(Map.of("message", "健康数据配置已保存"));
    }

    @Operation(summary = "手动触发 Intervals.icu 数据同步")
    @PostMapping("/health/intervals-sync")
    public Result<?> syncIntervalsNow(@RequestBody(required = false) Map<String, String> body) {
        Long userId = getCurrentUserId();
        LocalDate yesterday = LocalDate.now().minusDays(1);
        if (body != null && body.containsKey("date")) {
            yesterday = LocalDate.parse(body.get("date"));
        }
        int count = intervalsSyncService.syncRange(yesterday, yesterday, userId);
        return Result.ok(Map.of("synced", count, "date", yesterday.toString()));
    }

    @Operation(summary = "一次性修复：补跑所有缺失摘要的 session 滚动摘要")
    @PostMapping("/health/repair-memory")
    public Result<?> repairMemory() {
        int repaired = memoryTrigger.repairMissingSummaries();
        return Result.ok(Map.of("repaired", repaired));
    }
}
