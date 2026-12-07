package com.oh.knowledgehub.service.search;

import com.oh.knowledgehub.entity.DocMeta;
import com.oh.knowledgehub.entity.KbDocEdge;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.DocMetaMapper;
import com.oh.knowledgehub.mapper.KbDocEdgeMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.EmbeddingService;
import com.oh.knowledgehub.service.embedding.VectorIndexManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 统一检索引擎 —— 向量 + 图谱展开 + 分数修正。
 *
 * <p>搜索流程：
 *   1. 向量检索（FAISS，召回 top 20）
 *   2. 可信度加权 + 图谱展开（对 top 5 展开关联文档）
 *   3. session 去重 + 排序 → 返回 top 10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SearchService {

    private final EmbeddingService embeddingService;
    private final KbPersonalDocMapper docMapper;
    private final KbDocEdgeMapper edgeMapper;
    private final DocMetaMapper docMetaMapper;

    public SearchResult search(String query, Long userId) {
        // Step 1：向量检索
        float[] vector = embeddingService.embed(query);
        VectorIndexManager.SearchResult hits = embeddingService.searchSimilar(vector, 20);

        // Step 2：收集向量召回 ID + 批量加载
        List<Long> vectorIds = new ArrayList<>();
        for (int i = 0; i < hits.docIds().length; i++) {
            if (hits.scores()[i] < 0.3) continue;
            vectorIds.add(hits.docIds()[i]);
        }
        Map<Long, KbPersonalDoc> vectorDocMap = vectorIds.isEmpty()
                ? Map.of()
                : docMapper.selectBatchIds(vectorIds).stream()
                        .collect(Collectors.toMap(KbPersonalDoc::getId, d -> d));

        // 批量加载评分元数据，避免逐条 N+1
        Map<Long, DocMeta> metaMap = loadMetaBatch(vectorIds);

        // 构建向量命中 scored 列表
        List<ScoredDoc> scored = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        for (int i = 0; i < hits.docIds().length; i++) {
            if (hits.scores()[i] < 0.3) continue;
            KbPersonalDoc doc = vectorDocMap.get(hits.docIds()[i]);
            if (doc == null) continue;

            double score = hits.scores()[i];
            score *= getTrustWeight(doc.getStatus());
            // 个人数仓：评分加权（manual_score 优先，其次 score_total）
            score *= scoreBoost(metaMap.get(doc.getId()));
            seenIds.add(doc.getId());
            scored.add(new ScoredDoc(doc, score, "vector"));
        }

        // Step 3：图谱展开，先收集边和关联 ID
        Set<Long> graphDocIds = new HashSet<>();
        Map<Long, String> graphSources = new HashMap<>(); // dstDocId → "graph:relation"
        Map<Long, Double> graphBaseScores = new HashMap<>(); // dstDocId → base score

        // 批量查边，避免对 top5 逐条 N+1
        List<ScoredDoc> top = scored.subList(0, Math.min(5, scored.size()));
        List<Long> topIds = top.stream().map(sd -> sd.doc.getId()).toList();
        Map<Long, List<KbDocEdge>> edgesBySrc = topIds.isEmpty()
                ? Map.of()
                : edgeMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbDocEdge>()
                                .in(KbDocEdge::getSrcDocId, topIds))
                        .stream().collect(Collectors.groupingBy(KbDocEdge::getSrcDocId));

        for (ScoredDoc sd : top) {
            for (KbDocEdge edge : edgesBySrc.getOrDefault(sd.doc.getId(), List.of())) {
                if (seenIds.contains(edge.getDstDocId())) continue;
                if (graphDocIds.contains(edge.getDstDocId())) continue;
                double relationWeight = getRelationWeight(edge.getRelation());
                graphDocIds.add(edge.getDstDocId());
                graphSources.put(edge.getDstDocId(), "graph:" + edge.getRelation());
                graphBaseScores.put(edge.getDstDocId(), sd.score * relationWeight);
            }
        }

        // 批量加载图谱关联文档
        Map<Long, KbPersonalDoc> graphDocMap = graphDocIds.isEmpty()
                ? Map.of()
                : docMapper.selectBatchIds(new ArrayList<>(graphDocIds)).stream()
                        .collect(Collectors.toMap(KbPersonalDoc::getId, d -> d));

        for (Long dstId : graphDocIds) {
            KbPersonalDoc related = graphDocMap.get(dstId);
            if (related == null) continue;
            seenIds.add(dstId);
            scored.add(new ScoredDoc(related, graphBaseScores.get(dstId), graphSources.get(dstId)));
        }

        // Step 4：排序 + session 去重
        scored.sort((a, b) -> Double.compare(b.score, a.score));

        Set<Long> seenSessions = new HashSet<>();
        List<SearchResultItem> items = new ArrayList<>();
        for (ScoredDoc sd : scored) {
            if (sd.doc == null) continue;
            Long sid = sd.doc.getSourceSessionId();
            if (sid != null && seenSessions.contains(sid)) continue;
            if (sid != null) seenSessions.add(sid);

            SearchResultItem item = new SearchResultItem();
            item.setDocId(sd.doc.getId());
            item.setTitle(sd.doc.getTitle());
            item.setStatus(sd.doc.getStatus());
            item.setTrustLevel(mapTrustLevel(sd.doc.getStatus()));
            item.setScore(sd.score);
            item.setEvidence(sd.source);
            item.setCreateSafety("exists");
            items.add(item);

            if (items.size() >= 10) break;
        }

        return new SearchResult(query, items);
    }

    // ==================== 内部 ====================

    private record ScoredDoc(KbPersonalDoc doc, double score, String source) {
    }

    /** 批量加载评分元数据（一次 in 查询，替代逐条 selectOne） */
    private Map<Long, DocMeta> loadMetaBatch(List<Long> docIds) {
        if (docIds == null || docIds.isEmpty()) return Map.of();
        try {
            return docMetaMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DocMeta>()
                            .in(DocMeta::getDocId, docIds))
                    .stream().collect(Collectors.toMap(DocMeta::getDocId, m -> m, (a, b) -> a));
        } catch (Exception e) {
            return Map.of();
        }
    }

    /**
     * 个人数仓评分加成：manual_score 优先，其次 score_total。
     * 加成范围 0.8~1.3，评分高的文档略升，休眠文档（0 分）降权。
     */
    private double scoreBoost(DocMeta meta) {
        if (meta == null) return 1.0;
        double s;
        if (meta.getManualScore() != null) {
            s = meta.getManualScore().doubleValue();
        } else if (meta.getScoreTotal() != null) {
            s = meta.getScoreTotal().doubleValue();
        } else {
            return 1.0;
        }
        if (s <= 0) return 0.3;          // DORMANT
        return 0.8 + s * 0.5;             // 0~1 分映射到 0.8~1.3
    }

    private double getTrustWeight(String status) {
        if (status == null) return 0.3;
        return switch (status) {
            case "PUBLISHED" -> 1.0;
            case "DRAFT" -> 0.5;
            case "DRAFT_LOW" -> 0.2;
            default -> 0.3;
        };
    }

    private double getRelationWeight(String relation) {
        if (relation == null) return 0.3;
        return switch (relation) {
            case "references" -> 0.7;
            case "supersedes" -> 0.9;
            case "part_of" -> 0.6;
            case "related_to" -> 0.4;
            default -> 0.3;
        };
    }

    private String mapTrustLevel(String status) {
        if (status == null) return "L4";
        return switch (status) {
            case "PUBLISHED" -> "L1";
            case "DRAFT" -> "L3";
            case "DRAFT_LOW" -> "L4";
            default -> "L4";
        };
    }
}
