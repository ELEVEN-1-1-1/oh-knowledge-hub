package com.oh.knowledgehub.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.DocMeta;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.entity.ScoreFeedback;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.DocMetaMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.mapper.ScoreFeedbackMapper;
import com.oh.knowledgehub.service.embedding.VectorIndexManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 个人数仓：Evaluator 管道（个人版 ETL）
 *
 * <p>五步串联：规则过滤 → 客观元数据 → 向量信号 → LLM 语义 → 加权合成。</p>
 * <p>仅 Step 4 调用 LLM，且语义字段严格枚举约束。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluatorService {

    /** 五维名称（顺序固定，与 score_breakdown JSON 一致） */
    public static final List<String> DIMENSIONS = List.of(
            "relevance", "novelty", "actionability", "trust", "timeliness");

    /** 初版维度权重（将被 ScoreOptimizer 拟合替换） */
    public static final Map<String, Double> DEFAULT_WEIGHTS = Map.of(
            "relevance", 0.30,
            "novelty", 0.25,
            "actionability", 0.20,
            "trust", 0.15,
            "timeliness", 0.10);

    /** 信号源初始置信度 */
    public static final Map<String, Double> DEFAULT_SIGNAL_CONFIDENCE = Map.of(
            "rule", 0.95,
            "source", 0.90,
            "vector", 0.70,
            "llm", 0.60);

    /** 规则过滤参数 */
    private static final int MIN_WORD_COUNT = 30;          // 少于 30 字直接休眠
    private static final List<String> SOURCE_BLACKLIST = List.of(
            "spam.example.com", "ad.example.net");          // 占位，按盘点结果填充

    private final KbPersonalDocMapper docMapper;
    private final DocMetaMapper docMetaMapper;
    private final ScoreFeedbackMapper scoreFeedbackMapper;
    private final EmbeddingService embeddingService;
    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;

    // ==================== Step 1: 规则过滤 ====================

    /**
     * 规则硬闸：通过返回 null，命中硬伤返回处置原因。
     * 确定性逻辑，零 LLM 成本。
     */
    public String ruleFilter(KbPersonalDoc doc) {
        String content = doc.getContentMd() == null ? "" : doc.getContentMd();
        if (content.strip().length() < MIN_WORD_COUNT) {
            return "content_too_short:" + content.length();
        }
        String url = extractField(doc, "url");
        if (url != null) {
            String host = url.replaceFirst("https?://", "").split("/")[0].toLowerCase();
            for (String bad : SOURCE_BLACKLIST) {
                if (host.equals(bad) || host.endsWith("." + bad)) {
                    return "blacklisted_source:" + host;
                }
            }
        }
        return null;
    }

    // ==================== Step 2: 客观元数据 ====================

    /**
     * 客观元数据提取（规则 + 来源自带）。返回 map，key 见 schema 客观字段。
     */
    public Map<String, Object> extractObjectiveMeta(KbPersonalDoc doc) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("source_type", "manual"); // 历史回灌默认 manual；采集链路接入后替换
        meta.put("word_count", doc.getContentMd() == null ? 0 : doc.getContentMd().length());
        meta.put("has_code", hasCodeBlock(doc.getContentMd()));
        if (doc.getCreatedAt() != null) meta.put("created_at", doc.getCreatedAt().toString());
        return meta;
    }

    private boolean hasCodeBlock(String md) {
        if (md == null) return false;
        return md.contains("```") || md.contains("~~~");
    }

    private String extractField(KbPersonalDoc doc, String key) {
        // 目前 KbPersonalDoc 无 url 字段；预留扩展位（tags 内可带 url:xxx）
        if (doc.getTags() == null) return null;
        for (String tag : doc.getTags().split(",")) {
            String t = tag.strip();
            if (t.startsWith(key + ":")) return t.substring(key.length() + 1);
        }
        return null;
    }

    // ==================== Step 3: 向量信号 ====================

    /**
     * 向量信号：相关性 + 新颖性。
     * 相关性用领域锚点相似度；锚点暂无时退化为与全库平均相似度。
     * 新颖性 = 1 - max(与已有文档相似度)。
     */
    public Map<String, Double> vectorSignals(KbPersonalDoc doc) {
        Map<String, Double> signals = new HashMap<>();
        try {
            String content = doc.getContentMd();
            if (content == null || content.isBlank()) {
                signals.put("relevance", 0.5);
                signals.put("novelty", 0.5);
                return signals;
            }
            float[] vec = embeddingService.embed(content.substring(0, Math.min(content.length(), 2000)));
            VectorIndexManager.SearchResult top = embeddingService.searchSimilar(vec, 5);

            double maxSim = 0;
            double sumSim = 0;
            int n = 0;
            if (top.docIds() != null) {
                for (int i = 0; i < top.docIds().length; i++) {
                    if (top.docIds()[i] == doc.getId()) continue; // 排除自身
                    double s = top.scores()[i];
                    maxSim = Math.max(maxSim, s);
                    sumSim += s;
                    n++;
                }
            }
            double avgSim = n > 0 ? sumSim / n : 0.3;   // 无邻居时保守假设
            double relevance = clamp01(avgSim);
            double novelty = clamp01(1 - maxSim);

            // 排除自身后 novelty 可能偏高，用平均相似度做下限校准
            if (n == 0) {
                novelty = 0.5;
            }
            signals.put("relevance", relevance);
            signals.put("novelty", novelty);
        } catch (Exception e) {
            log.warn("vector signal failed for doc {}: {}", doc.getId(), e.getMessage());
            signals.put("relevance", 0.5);
            signals.put("novelty", 0.5);
        }
        return signals;
    }

    // ==================== Step 4: LLM 语义字段 ====================

    /**
     * LLM 语义字段：content_type + actionability + domain。
     * 严格枚举约束，JSON 输出，非法值重试一次后降级默认。
     */
    public Map<String, Object> llmSemanticFields(KbPersonalDoc doc) {
        String content = doc.getContentMd();
        if (content == null || content.isBlank()) {
            return Map.of("content_type", "unknown", "actionability", "medium", "domain", "unknown");
        }
        String snippet = content.substring(0, Math.min(content.length(), 1500));
        String system = """
                你是知识入库评估器。根据文档内容输出 JSON，严格使用以下枚举值：
                {
                  "content_type": "tutorial" | "fact" | "opinion" | "todo",
                  "actionability": "high" | "medium" | "low",
                  "domain": "programming" | "ai" | "health" | "finance" | "design" | "psychology" | "other"
                }
                只输出 JSON，不要解释。""";
        try {
            String resp = llmClient.lightChatSync(system,
                    "文档标题: " + doc.getTitle() + "\n内容:\n" + snippet, true);
            Map<String, Object> parsed = parseEnumJson(resp);
            if (parsed != null) return parsed;
            // 重试一次
            resp = llmClient.lightChatSync(system,
                    "文档标题: " + doc.getTitle() + "\n内容:\n" + snippet, true);
            parsed = parseEnumJson(resp);
            if (parsed != null) return parsed;
        } catch (Exception e) {
            log.warn("LLM semantic extraction failed for doc {}: {}", doc.getId(), e.getMessage());
        }
        return Map.of("content_type", "unknown", "actionability", "medium", "domain", "unknown");
    }

    private Map<String, Object> parseEnumJson(String resp) {
        if (resp == null) return null;
        try {
            String json = resp;
            int start = json.indexOf('{');
            int end = json.lastIndexOf('}');
            if (start >= 0 && end > start) json = json.substring(start, end + 1);
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
            // 校验枚举合法性
            if (!Set.of("tutorial", "fact", "opinion", "todo", "unknown").contains(map.get("content_type"))) return null;
            if (!Set.of("high", "medium", "low", "unknown").contains(map.get("actionability"))) return null;
            if (!Set.of("programming", "ai", "health", "finance", "design", "psychology", "other", "unknown").contains(map.get("domain"))) return null;
            return map;
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== Step 5: 加权合成 ====================

    /**
     * 完整评估一篇文档，写入 t_doc_meta。返回评估结果。
     */
    @Transactional
    public DocMeta evaluate(KbPersonalDoc doc) {
        return evaluate(doc, true);
    }

    /**
     * 评估一篇文档。skipLlm=true 时跳过 Step 4（历史回灌用，控制成本）。
     */
    @Transactional
    public DocMeta evaluate(KbPersonalDoc doc, boolean skipLlm) {
        // Step 1 规则硬闸
        String reject = ruleFilter(doc);
        DocMeta meta = new DocMeta();
        meta.setDocId(doc.getId());
        if (reject != null) {
            meta.setStage("DORMANT");
            meta.setScoreTotal(BigDecimal.ZERO);
            meta.setScoreBreakdown("{}");
            meta.setConfidence(BigDecimal.ONE);
            meta.setScoreOrigin("computed");
            meta.setMetaJson("{\"reject_reason\":\"" + reject + "\"}");
            upsertMeta(meta);
            return meta;
        }

        // Step 2 客观元数据
        Map<String, Object> metaJson = extractObjectiveMeta(doc);

        // Step 3 向量信号
        Map<String, Double> vector = vectorSignals(doc);
        double relevance = vector.get("relevance");
        double novelty = vector.get("novelty");

        // Step 4 LLM 语义字段（回灌时跳过，用保守默认值）
        Map<String, Object> semantic;
        if (skipLlm) {
            semantic = Map.of("content_type", "unknown", "actionability", "medium", "domain", "unknown");
        } else {
            semantic = llmSemanticFields(doc);
        }
        metaJson.putAll(semantic);

        // 维度分
        double actionability = switch (String.valueOf(semantic.get("actionability"))) {
            case "high" -> 1.0;
            case "low" -> 0.1;
            default -> 0.5;
        };
        double trust = trustScore(doc, String.valueOf(metaJson.get("source_type")));
        double timeliness = timelinessScore(doc.getCreatedAt(), String.valueOf(semantic.get("domain")));

        Map<String, Double> breakdown = new LinkedHashMap<>();
        breakdown.put("relevance", clamp01(relevance));
        breakdown.put("novelty", clamp01(novelty));
        breakdown.put("actionability", clamp01(actionability));
        breakdown.put("trust", clamp01(trust));
        breakdown.put("timeliness", clamp01(timeliness));

        double total = 0;
        for (String dim : DIMENSIONS) {
            total += breakdown.get(dim) * DEFAULT_WEIGHTS.get(dim);
        }
        total = clamp01(total);

        // 置信度：signal 融合，边际递减
        double conf = 0;
        int signalCount = 2; // rule + source
        conf += DEFAULT_SIGNAL_CONFIDENCE.get("rule");
        conf += DEFAULT_SIGNAL_CONFIDENCE.get("source");
        if (vector.get("relevance") != null) { conf += DEFAULT_SIGNAL_CONFIDENCE.get("vector"); signalCount++; }
        if (semantic.containsKey("content_type")) { conf += DEFAULT_SIGNAL_CONFIDENCE.get("llm"); signalCount++; }
        double confidence = conf / (1 + signalCount);

        meta.setStage("EVALUATING");
        meta.setScoreTotal(BigDecimal.valueOf(round4(total)));
        meta.setScoreBreakdown(toJson(breakdown));
        meta.setConfidence(BigDecimal.valueOf(round4(confidence)));
        meta.setSignalWeights(toJson(DEFAULT_SIGNAL_CONFIDENCE));
        meta.setScoreOrigin("computed");
        meta.setMetaJson(toJson(metaJson));
        upsertMeta(meta);
        return meta;
    }

    private double trustScore(KbPersonalDoc doc, String sourceType) {
        // 历史回灌的 manual 文档 = 人工确认过，可信度给高
        return switch (sourceType) {
            case "manual" -> 0.85;
            case "book" -> 0.9;
            case "paper" -> 0.9;
            case "official_doc" -> 0.85;
            case "webpage" -> 0.5;
            default -> 0.5;
        };
    }

    private double timelinessScore(LocalDateTime createdAt, String domain) {
        if (createdAt == null) return 0.7;
        long days = Duration.between(createdAt, LocalDateTime.now()).toDays();
        if (days < 0) days = 0;
        // 半衰期衰减：编程/ai 领域 90 天，其他 180 天
        double tau = ("programming".equals(domain) || "ai".equals(domain)) ? 90.0 : 180.0;
        return Math.exp(-days / tau);
    }

    private void upsertMeta(DocMeta meta) {
        DocMeta existing = docMetaMapper.selectOne(
                new LambdaQueryWrapper<DocMeta>().eq(DocMeta::getDocId, meta.getDocId()));
        if (existing != null) {
            meta.setId(existing.getId());
            docMetaMapper.updateById(meta);
        } else {
            docMetaMapper.insert(meta);
        }
    }

    private double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private double round4(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return "{}";
        }
    }

    // ==================== 历史回灌评估（方案 A） ====================

    /**
     * 历史回灌：对现有知识库全量 PUBLISHED 文档跑评估。
     * 幂等：重跑会覆盖已有 DocMeta。
     */
    public Map<String, Object> rerunHistorical() {
        List<KbPersonalDoc> docs = docMapper.selectList(
                new LambdaQueryWrapper<KbPersonalDoc>().eq(KbPersonalDoc::getStatus, "PUBLISHED"));
        int total = docs.size();
        int admitted = 0;
        int dormant = 0;
        int failed = 0;
        long start = System.currentTimeMillis();
        for (KbPersonalDoc doc : docs) {
            try {
                DocMeta meta = evaluate(doc, true); // 方案 A：跳过 LLM，控制成本
                if ("DORMANT".equals(meta.getStage())) dormant++;
                else admitted++;
            } catch (Exception e) {
                failed++;
                log.error("evaluate doc {} failed: {}", doc.getId(), e.getMessage());
            }
        }
        long ms = System.currentTimeMillis() - start;
        log.info("Historical eval done: total={}, admitted={}, dormant={}, failed={}, {}ms",
                total, admitted, dormant, failed, ms);
        return Map.of(
                "total", total,
                "admitted", admitted,
                "dormant", dormant,
                "failed", failed,
                "durationMs", ms);
    }

    // ==================== 分数修改与理想分 ====================

    /** 查询评估明细（无记录返回 null） */
    public DocMeta getMeta(Long docId) {
        return docMetaMapper.selectOne(
                new LambdaQueryWrapper<DocMeta>().eq(DocMeta::getDocId, docId));
    }

    /** 批量查询评分摘要（列表页用）：docId → {score, stage, origin, ideal} */
    public Map<Long, Map<String, Object>> batchMeta(List<Long> docIds) {
        if (docIds == null || docIds.isEmpty()) return Map.of();
        List<DocMeta> metas = docMetaMapper.selectList(
                new LambdaQueryWrapper<DocMeta>().in(DocMeta::getDocId, docIds));
        Map<Long, Map<String, Object>> out = new LinkedHashMap<>();
        for (DocMeta m : metas) {
            Map<String, Object> brief = new LinkedHashMap<>();
            brief.put("score", m.getScoreTotal());
            brief.put("manual", m.getManualScore());
            brief.put("stage", m.getStage());
            brief.put("origin", m.getScoreOrigin());
            brief.put("ideal", m.getIdealScore());
            out.put(m.getDocId(), brief);
        }
        return out;
    }

    /** 按 ID 评估（幂等，重复评估覆盖） */
    public DocMeta evaluateById(Long docId) {
        KbPersonalDoc doc = docMapper.selectById(docId);
        if (doc == null) throw new IllegalArgumentException("doc not found: " + docId);
        return evaluate(doc);
    }

    /**
     * 用户修改总分（manual）。不反向改维度分，只记 feedback 轨迹。
     */
    @Transactional
    public DocMeta updateManualScore(Long docId, BigDecimal newScore) {
        DocMeta meta = getOrThrow(docId);
        recordFeedback(docId, "total", null, meta.getScoreTotal(), newScore);
        meta.setManualScore(newScore);
        meta.setScoreTotal(newScore);
        meta.setScoreOrigin("manual");
        meta.setFeedbackCount((meta.getFeedbackCount() == null ? 0 : meta.getFeedbackCount()) + 1);
        docMetaMapper.updateById(meta);
        return meta;
    }

    /**
     * 用户修改维度分。触发公式实时重算总分（manual 覆盖失效，重算后 origin=computed）。
     */
    @Transactional
    public DocMeta updateDimensionScore(Long docId, String dimension, BigDecimal newValue) {
        if (!DIMENSIONS.contains(dimension)) throw new IllegalArgumentException("unknown dimension: " + dimension);
        DocMeta meta = getOrThrow(docId);
        Map<String, Double> breakdown = parseBreakdown(meta.getScoreBreakdown());
        BigDecimal old = BigDecimal.valueOf(breakdown.getOrDefault(dimension, 0.0));
        recordFeedback(docId, "dimension", dimension, old, newValue);

        breakdown.put(dimension, clamp01(newValue.doubleValue()));
        double total = 0;
        for (String dim : DIMENSIONS) {
            total += breakdown.get(dim) * DEFAULT_WEIGHTS.get(dim);
        }
        meta.setScoreBreakdown(toJson(breakdown));
        meta.setScoreTotal(BigDecimal.valueOf(round4(clamp01(total))));
        meta.setScoreOrigin("computed"); // 维度被改后总分回到公式语义
        meta.setFeedbackCount((meta.getFeedbackCount() == null ? 0 : meta.getFeedbackCount()) + 1);
        docMetaMapper.updateById(meta);
        return meta;
    }

    /**
     * 填写理想分数（显式监督信号）。只进训练集，不参与当前总分。
     */
    @Transactional
    public DocMeta updateIdealScore(Long docId, BigDecimal idealScore, String notes) {
        DocMeta meta = getOrThrow(docId);
        recordFeedback(docId, "ideal", null, meta.getIdealScore(), idealScore);
        meta.setIdealScore(idealScore);
        meta.setIdealNotes(notes);
        meta.setIdealAt(LocalDateTime.now());
        docMetaMapper.updateById(meta);
        return meta;
    }

    private void recordFeedback(Long docId, String field, String dimension,
                                BigDecimal oldValue, BigDecimal newValue) {
        ScoreFeedback fb = new ScoreFeedback();
        fb.setDocId(docId);
        fb.setField(field);
        fb.setDimension(dimension);
        fb.setOldValue(oldValue);
        fb.setNewValue(newValue);
        scoreFeedbackMapper.insert(fb);
    }

    /**
     * 行为埋点：隐式反馈（read = 点开停留>10s，收藏/归档等动作由前端在分类变更时触发）。
     * 目前仅计数反馈次数，权重漂移校准在 ScoreOptimizer 侧消费。
     */
    public void recordBehavior(Long docId, String action) {
        if (action == null) return;
        try {
            DocMeta meta = getOrThrow(docId);
            meta.setFeedbackCount((meta.getFeedbackCount() == null ? 0 : meta.getFeedbackCount()) + 1);
            docMetaMapper.updateById(meta);
            log.debug("behavior recorded: doc={}, action={}", docId, action);
        } catch (Exception e) {
            log.warn("behavior record failed for doc {}: {}", docId, e.getMessage());
        }
    }

    private DocMeta getOrThrow(Long docId) {
        DocMeta meta = docMetaMapper.selectOne(
                new LambdaQueryWrapper<DocMeta>().eq(DocMeta::getDocId, docId));
        if (meta == null) throw new IllegalArgumentException("doc_meta not found for doc: " + docId);
        return meta;
    }

    private Map<String, Double> parseBreakdown(String json) {
        if (json == null || json.isBlank()) {
            Map<String, Double> m = new LinkedHashMap<>();
            for (String d : DIMENSIONS) m.put(d, 0.0);
            return m;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            Map<String, Double> m = new LinkedHashMap<>();
            for (String d : DIMENSIONS) m.put(d, 0.0);
            return m;
        }
    }
}
