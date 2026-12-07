package com.oh.knowledgehub.service.health;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * 解析华为健康导出的 JSON 文件并导入到 t_health_daily 表。
 * <p>
 * 华为 JSON 格式：每分钟一条记录，按 type 区分数据类型。
 * 导入时按日期聚合，每天一条记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthDataImportService {

    private final HealthDailyMapper healthDailyMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 华为 type 常量
    private static final int TYPE_DYNAMIC_HEARTRATE = 7;    // 动态心率（含静息）
    private static final int TYPE_SLEEP_DETAIL = 9;          // 睡眠分期明细
    private static final int TYPE_STRESS = 11;               // 压力
    private static final int TYPE_EXERCISE_INTENSITY = 12;   // 运动强度
    private static final int TYPE_BLOOD_OXYGEN = 16;         // 血氧
    private static final int TYPE_HRV = 500044;              // 心率变异性
    private static final int TYPE_RESTING_HR = 500024;       // 静息心率
    private static final int TYPE_STRESS_V2 = 500026;        // 压力 v2
    private static final int TYPE_EMOTION = 500031;          // 情绪

    public record ImportResult(int totalRecords, int daysSaved, List<String> errors) {}

    /**
     * 解析并导入华为健康 JSON 文件
     */
    public ImportResult importJson(MultipartFile file, Long userId) {
        List<String> errors = new ArrayList<>();
        int total = 0;

        try {
            JsonNode root = objectMapper.readTree(file.getInputStream());
            if (!root.isArray()) {
                errors.add("JSON 格式错误：期望数组");
                return new ImportResult(0, 0, errors);
            }

            // 按日期分组聚合
            Map<LocalDate, DayAggregator> dayMap = new LinkedHashMap<>();
            for (JsonNode node : root) {
                total++;
                try {
                    int type = node.path("type").asInt();
                    long startTime = node.path("startTime").asLong();
                    LocalDate date = Instant.ofEpochMilli(startTime)
                            .atZone(ZoneId.of("Asia/Shanghai"))
                            .toLocalDate();

                    DayAggregator agg = dayMap.computeIfAbsent(date, d -> new DayAggregator());

                    JsonNode samples = node.path("samplePoints");
                    for (JsonNode sp : samples) {
                        String key = sp.path("key").asText();
                        double value = parseDouble(sp.path("value").asText());
                        agg.add(type, key, value);
                    }
                } catch (Exception e) {
                    errors.add("记录 " + total + " 解析失败: " + e.getMessage());
                }
            }

            // 写入数据库
            int saved = 0;
            for (Map.Entry<LocalDate, DayAggregator> entry : dayMap.entrySet()) {
                LocalDate date = entry.getKey();
                DayAggregator agg = entry.getValue();

                HealthDaily existing = healthDailyMapper.findByDate(userId, date);
                HealthDaily hd = Objects.requireNonNullElseGet(existing, HealthDaily::new);

                if (existing == null) {
                    hd.setUserId(userId);
                    hd.setDate(date);
                }

                // 静息心率
                if (agg.restingHrCount > 0) {
                    hd.setRestingHr((int) Math.round(agg.restingHrSum / agg.restingHrCount));
                }
                // 睡眠（从睡眠分期聚合）
                if (agg.sleepSecs > 0) {
                    hd.setSleepSecs(agg.sleepSecs);
                }
                // 步数（运动强度包含步数）
                if (agg.steps > 0) {
                    hd.setSteps(agg.steps);
                }

                if (existing == null) {
                    healthDailyMapper.insert(hd);
                } else {
                    healthDailyMapper.updateById(hd);
                }
                saved++;
            }

            log.info("[HealthImport] 导入完成: {} 条原始记录 → {} 天数据, {} 个错误",
                    total, saved, errors.size());
            return new ImportResult(total, saved, errors);

        } catch (Exception e) {
            log.error("[HealthImport] 导入失败", e);
            errors.add("导入失败: " + e.getMessage());
            return new ImportResult(total, 0, errors);
        }
    }

    private double parseDouble(String s) {
        if (s == null || s.isBlank()) return 0;
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
    }

    /**
     * 按天聚合器
     */
    private static class DayAggregator {
        double restingHrSum = 0;
        int restingHrCount = 0;
        int sleepSecs = 0;
        int steps = 0;

        void add(int type, String key, double value) {
            switch (type) {
                case TYPE_DYNAMIC_HEARTRATE:
                    // DATA_POINT_DYNAMIC_HEARTRATE 每分钟心率，取日均
                    if (value > 0) {
                        restingHrSum += value;
                        restingHrCount++;
                    }
                    break;
                case TYPE_RESTING_HR:
                    // DATA_POINT_RESTING_HEART_RATE 静息心率
                    if (value > 0) {
                        restingHrSum += value;
                        restingHrCount++;
                    }
                    break;
                case TYPE_SLEEP_DETAIL:
                    // 睡眠分期，每条记录 60 秒
                    sleepSecs += 60;
                    break;
                case TYPE_EXERCISE_INTENSITY:
                case 200005: // ACTIVE_HOUR
                    if (key.contains("STEP") || key.contains("step")) {
                        steps += (int) value;
                    }
                    break;
            }
        }
    }
}
