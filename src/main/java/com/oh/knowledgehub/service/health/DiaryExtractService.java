package com.oh.knowledgehub.service.health;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 从当天的日记文本中提取心理状态（压力、情绪、归因）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DiaryExtractService {

    private final KbPersonalDocMapper docMapper;
    private final HealthDailyMapper healthDailyMapper;
    private final LlmClient llmClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 提取指定日期的日记心理状态
     */
    public HealthDaily extract(LocalDate date, Long userId) {
        // 1. 获取当天所有日记文本
        String diaryText = collectDailyDiary(date);
        if (diaryText == null || diaryText.isBlank()) {
            log.info("[DiaryExtract] {} 无日记文本，跳过", date);
            return null;
        }

        // 2. 调用 LLM 提取
        String systemPrompt = "请严格按 JSON 格式返回提取结果，不要添加任何解释文字。";
        String userPrompt = buildExtractPrompt(diaryText);

        log.info("[DiaryExtract] 开始提取 {} 的心理状态，日记长度 {} 字符", date, diaryText.length());
        String raw = llmClient.lightChatSync(systemPrompt, userPrompt, true);

        // 3. 解析 JSON
        JsonNode node;
        try {
            node = objectMapper.readTree(raw);
        } catch (IOException e) {
            log.error("[DiaryExtract] JSON 解析失败: {}", raw);
            return null;
        }

        int pressure = node.path("pressure").asInt(0);
        String emotion = node.path("emotion").asText("");
        String attribution = node.path("attribution").asText("");

        if (pressure == 0 && emotion.isEmpty()) {
            log.warn("[DiaryExtract] 提取结果为空: {}", raw);
            return null;
        }

        // 4. 写入 health_daily
        HealthDaily hd = healthDailyMapper.findByDate(userId, date);
        if (hd == null) {
            hd = new HealthDaily();
            hd.setUserId(userId);
            hd.setDate(date);
            healthDailyMapper.insert(hd);
        }
        hd.setPressure(pressure);
        hd.setEmotion(emotion);
        hd.setAttribution(attribution);
        healthDailyMapper.updateById(hd);

        log.info("[DiaryExtract] {} 提取完成: pressure={}, emotion={}, attribution={}", date, pressure, emotion, attribution);
        return hd;
    }

    /**
     * 收集当天所有日记文本（Crucible / Meditation 类别）
     */
    private String collectDailyDiary(LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.atTime(LocalTime.MAX);

        List<KbPersonalDoc> docs = docMapper.selectList(
                new LambdaQueryWrapper<KbPersonalDoc>()
                        .eq(KbPersonalDoc::getUserId, 1L)
                        .between(KbPersonalDoc::getCreatedAt, dayStart, dayEnd)
                        .and(w -> w
                                .like(KbPersonalDoc::getCategory, "Crucible")
                                .or()
                                .like(KbPersonalDoc::getCategory, "Meditation")
                                .or()
                                .like(KbPersonalDoc::getCategory, "Crucible")
                        )
                        .orderByAsc(KbPersonalDoc::getCreatedAt)
        );

        if (docs.isEmpty()) {
            // 也尝试按 tags 查找
            docs = docMapper.selectList(
                    new LambdaQueryWrapper<KbPersonalDoc>()
                            .eq(KbPersonalDoc::getUserId, 1L)
                            .between(KbPersonalDoc::getCreatedAt, dayStart, dayEnd)
                            .and(w -> w
                                    .like(KbPersonalDoc::getTags, "日记")
                                    .or()
                                    .like(KbPersonalDoc::getTags, "沉思")
                            )
                            .orderByAsc(KbPersonalDoc::getCreatedAt)
            );
        }

        if (docs.isEmpty()) return "";

        return docs.stream()
                .map(d -> d.getContentMd() != null ? d.getContentMd() : "")
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private String buildExtractPrompt(String diaryText) {
        return """
               请阅读以下日记文本，提取当天的心理状态。

               提取规则：
               - pressure: 1-5 整数，代表当天主观压力程度。
                 1=完全放松，3=有压力但可处理，5=极度高压
                 依据：文中是否有紧迫感、困扰、无法解决的情绪负荷，而不是根据事务量判断。
               - emotion: 一到三个词描述核心情绪状态，自由文本
               - attribution: 一句话说明压力或情绪的主要来源。
                 如果文本没有明确指向，填"文中未明确提及"。
                 不要推测日记未写的内容。

               返回格式（仅 JSON）：
               {"pressure": 3, "emotion": "焦虑", "attribution": "项目截止日前进度落后"}

               日记文本：
               """ + diaryText;
    }
}
