package com.oh.knowledgehub.service.health;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

/**
 * 从 Intervals.icu API 拉取每日健康数据并入库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntervalsIcuSyncService {

    private static final String API_URL = "https://intervals.icu/api/v1/athlete/0/wellness";
    private static final String AUTH_USERNAME = "API_KEY";

    private final KbProperties kbProperties;
    private final HealthDailyMapper healthDailyMapper;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 拉取指定日期范围的 wellness 数据并 upsert
     */
    public int syncRange(LocalDate oldest, LocalDate newest, Long userId) {
        String apiKey = kbProperties.getHealth().getIntervalsApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[IntervalsSync] API key 未配置，跳过同步");
            return 0;
        }

        String url = API_URL + "?oldest=" + oldest + "&newest=" + newest;
        log.info("[IntervalsSync] 拉取 {} ~ {}", oldest, newest);

        try {
            HttpHeaders headers = new HttpHeaders();
            String auth = AUTH_USERNAME + ":" + apiKey;
            String encoded = Base64.getEncoder().encodeToString(
                    auth.getBytes(StandardCharsets.UTF_8));
            headers.set("Authorization", "Basic " + encoded);

            ResponseEntity<String> resp = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), String.class);

            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                log.error("[IntervalsSync] API 返回非 2xx: {}", resp.getStatusCode());
                return 0;
            }

            List<HealthDaily> records = parseResponse(resp.getBody(), userId);
            return upsertRecords(records);

        } catch (Exception e) {
            log.error("[IntervalsSync] 拉取失败: {}", e.getMessage());
            return 0;
        }
    }

    /**
     * 解析 Intervals.icu wellness API 返回的 JSON 数组
     */
    private List<HealthDaily> parseResponse(String body, Long userId) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        List<HealthDaily> records = new java.util.ArrayList<>();

        for (JsonNode node : root) {
            HealthDaily hd = new HealthDaily();
            hd.setUserId(userId);

            String dateStr = node.path("id").asText(null);
            if (dateStr == null) continue;
            hd.setDate(LocalDate.parse(dateStr));

            // restingHR
            if (!node.path("restingHR").isNull()) {
                hd.setRestingHr(node.path("restingHR").asInt());
            }
            // sleepSecs
            if (!node.path("sleepSecs").isNull()) {
                hd.setSleepSecs(node.path("sleepSecs").asInt());
            }
            // sleepScore
            if (!node.path("sleepScore").isNull()) {
                hd.setSleepScore(node.path("sleepScore").asDouble());
            }
            // sleepQuality
            if (!node.path("sleepQuality").isNull()) {
                hd.setSleepQuality(node.path("sleepQuality").asInt());
            }
            // steps
            if (!node.path("steps").isNull()) {
                hd.setSteps(node.path("steps").asInt());
            }

            records.add(hd);
        }

        log.info("[IntervalsSync] 解析到 {} 条记录", records.size());
        return records;
    }

    /**
     * Upsert: 按 (date, user_id) 去重，存在则更新身体数据字段，不存在则插入
     */
    private int upsertRecords(List<HealthDaily> records) {
        int saved = 0;
        for (HealthDaily r : records) {
            HealthDaily existing = healthDailyMapper.findByDate(r.getUserId(), r.getDate());
            if (existing != null) {
                // 只更新身体数据，不覆盖已有的主观数据
                existing.setRestingHr(r.getRestingHr());
                existing.setSleepSecs(r.getSleepSecs());
                existing.setSleepScore(r.getSleepScore());
                existing.setSleepQuality(r.getSleepQuality());
                existing.setSteps(r.getSteps());
                healthDailyMapper.updateById(existing);
            } else {
                healthDailyMapper.insert(r);
            }
            saved++;
        }
        log.info("[IntervalsSync] upsert {} 条记录", saved);
        return saved;
    }
}
