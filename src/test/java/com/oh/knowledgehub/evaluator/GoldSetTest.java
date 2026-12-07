package com.oh.knowledgehub.evaluator;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.DocMeta;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.DocMetaMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.EvaluatorService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 金标准集回归测试（质量层验证）
 *
 * <p>数据来源：src/test/resources/goldset/goldset.json
 * 每轮打分逻辑改动后运行，指标涨跌作为回归依据。</p>
 *
 * <p>说明：goldset.json 需要人工标注后启用（默认 @Disabled）。</p>
 */
@SpringBootTest
@Disabled("需要人工标注金标准集后启用")
class GoldSetTest {

    @Autowired
    private EvaluatorService evaluatorService;
    @Autowired
    private DocMetaMapper docMetaMapper;
    @Autowired
    private KbPersonalDocMapper docMapper;
    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 金标准集结构：
     * {
     *   "samples": [
     *     {"docId": 82, "label": "admit"},   // 应入库
     *     {"docId": 672, "label": "dormant"} // 应过滤
     *   ]
     * }
     */
    @Test
    void goldSetRecall() throws Exception {
        List<GoldSample> samples = loadGoldSet();
        if (samples.isEmpty()) {
            fail("金标准集为空，请先标注 src/test/resources/goldset/goldset.json");
        }
        int admitExpected = 0, admitHit = 0;
        int dormantExpected = 0, dormantHit = 0;

        for (GoldSample s : samples) {
            KbPersonalDoc doc = docMapper.selectById(s.docId());
            if (doc == null) continue;
            // 用当前规则重新评估（复用现有评估结果，避免重跑 LLM）
            DocMeta meta = docMetaMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DocMeta>()
                            .eq(DocMeta::getDocId, s.docId()));
            if (meta == null) continue;
            String stage = meta.getStage();
            if ("admit".equals(s.label())) {
                admitExpected++;
                if (!"DORMANT".equals(stage)) admitHit++;
            } else {
                dormantExpected++;
                if ("DORMANT".equals(stage)) dormantHit++;
            }
        }

        double recall = admitExpected > 0 ? (double) admitHit / admitExpected : 1;
        double precision = dormantExpected > 0 ? (double) dormantHit / dormantExpected : 1;
        System.out.printf("[GOLDSET] admit recall=%.2f (%d/%d), dormant precision=%.2f (%d/%d)%n",
                recall, admitHit, admitExpected, precision, dormantHit, dormantExpected);

        assertTrue(recall >= 0.8, "入库召回率低于 80%: " + recall);
        assertTrue(precision >= 0.8, "过滤精确率低于 80%: " + precision);
    }

    private List<GoldSample> loadGoldSet() throws Exception {
        var resource = getClass().getResourceAsStream("/goldset/goldset.json");
        if (resource == null) return List.of();
        String json = new String(resource.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        Map<String, List<Map<String, Object>>> root = objectMapper.readValue(json, new TypeReference<>() {});
        List<Map<String, Object>> samples = root.getOrDefault("samples", List.of());
        return samples.stream()
                .map(m -> new GoldSample(((Number) m.get("docId")).longValue(),
                        String.valueOf(m.get("label"))))
                .toList();
    }

    record GoldSample(Long docId, String label) {}
}
