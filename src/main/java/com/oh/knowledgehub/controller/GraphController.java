package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.dto.GraphEdge;
import com.oh.knowledgehub.dto.GraphNode;
import com.oh.knowledgehub.dto.GraphVizResponse;
import com.oh.knowledgehub.dto.SubgraphResponse;
import com.oh.knowledgehub.entity.KbDocEdge;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.KbDocEdgeMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.graph.EdgeBackfillService;
import com.oh.knowledgehub.service.graph.GraphLinker;
import com.oh.knowledgehub.workspace.KbRetrievalGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 图谱链路控制器 —— 边回填、可视化、手动关联/断边
 */
@RestController
@RequestMapping("/kb/graph")
@RequiredArgsConstructor
@Tag(name = "Graph", description = "知识图谱：回填、可视化、手动关联")
public class GraphController {

    private final KbPersonalDocMapper personalDocMapper;
    private final KbDocEdgeMapper docEdgeMapper;
    private final GraphLinker graphLinker;
    private final EdgeBackfillService edgeBackfillService;
    private final KbRetrievalGateway retrievalGateway;

    // ==================== P0: 边回填 ====================

    @Operation(summary = "回填已有文档的图边（解析 [[wikilink]]）")
    @PostMapping("/backfill")
    public Result<EdgeBackfillService.BackfillResult> backfill() {
        EdgeBackfillService.BackfillResult result = edgeBackfillService.backfill();
        return Result.ok(result);
    }

    // ==================== P1: 图可视化 API ====================

    @Operation(summary = "获取全量图可视化数据")
    @GetMapping("/viz")
    public Result<GraphVizResponse> getGraphViz() {
        // 1. 查询所有文档 → 节点
        List<KbPersonalDoc> docs = personalDocMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbPersonalDoc>()
                        .orderByDesc(KbPersonalDoc::getId));

        if (docs.isEmpty()) {
            return Result.ok(new GraphVizResponse(List.of(), List.of(), null));
        }

        Set<Long> docIds = docs.stream().map(KbPersonalDoc::getId).collect(Collectors.toSet());

        // 2. 查询关联边
        List<KbDocEdge> edges = docEdgeMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbDocEdge>()
                        .in(KbDocEdge::getSrcDocId, docIds));

        // 3. 统计每条边的出边数（用于节点大小）
        Map<Long, Integer> edgeCountMap = new HashMap<>();
        for (KbDocEdge edge : edges) {
            edgeCountMap.merge(edge.getSrcDocId(), 1, Integer::sum);
            edgeCountMap.merge(edge.getDstDocId(), 1, Integer::sum);
        }

        // 4. 构建节点列表
        List<GraphNode> nodes = docs.stream()
                .map(doc -> GraphNode.builder()
                        .id(doc.getId())
                        .title(doc.getTitle())
                        .status(doc.getStatus())
                        .trustLevel(mapTrustLevel(doc.getStatus()))
                        .category(doc.getCategory())
                        .docType("personal")
                        .edgeCount(edgeCountMap.getOrDefault(doc.getId(), 0))
                        .build())
                .collect(Collectors.toList());

        // 5. 构建边列表
        List<GraphEdge> edgeDtos = edges.stream()
                .map(e -> GraphEdge.builder()
                        .source(e.getSrcDocId())
                        .target(e.getDstDocId())
                        .relation(e.getRelation())
                        .weight(getRelationWeight(e.getRelation()))
                        .sourceType(e.getSource())
                        .build())
                .collect(Collectors.toList());

        return Result.ok(new GraphVizResponse(nodes, edgeDtos, null));
    }

    @Operation(summary = "获取指定文档的局部子图（一跳/两跳）")
    @GetMapping("/viz/{docId}")
    public Result<SubgraphResponse> getNodeSubgraph(
            @PathVariable Long docId,
            @RequestParam(defaultValue = "1") int depth) {
        KbPersonalDoc centerDoc = personalDocMapper.selectById(docId);
        if (centerDoc == null) {
            return Result.notFound("文档不存在");
        }

        Set<Long> involvedIds = new HashSet<>();
        involvedIds.add(docId);

        List<KbDocEdge> allEdges = new ArrayList<>();
        Set<Long> frontier = new HashSet<>(Set.of(docId));

        for (int d = 0; d < depth; d++) {
            if (frontier.isEmpty()) break;

            List<KbDocEdge> outEdges = docEdgeMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbDocEdge>()
                            .in(KbDocEdge::getSrcDocId, frontier));
            List<KbDocEdge> inEdges = docEdgeMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbDocEdge>()
                            .in(KbDocEdge::getDstDocId, frontier));

            allEdges.addAll(outEdges);
            allEdges.addAll(inEdges);

            Set<Long> nextFrontier = new HashSet<>();
            for (KbDocEdge e : outEdges) {
                if (!involvedIds.contains(e.getDstDocId())) {
                    nextFrontier.add(e.getDstDocId());
                    involvedIds.add(e.getDstDocId());
                }
            }
            for (KbDocEdge e : inEdges) {
                if (!involvedIds.contains(e.getSrcDocId())) {
                    nextFrontier.add(e.getSrcDocId());
                    involvedIds.add(e.getSrcDocId());
                }
            }
            frontier = nextFrontier;
        }

        // 构建节点
        List<KbPersonalDoc> involvedDocs = personalDocMapper.selectBatchIds(involvedIds);
        Map<Long, Integer> edgeCountMap = new HashMap<>();
        for (KbDocEdge e : allEdges) {
            edgeCountMap.merge(e.getSrcDocId(), 1, Integer::sum);
            edgeCountMap.merge(e.getDstDocId(), 1, Integer::sum);
        }

        List<GraphNode> nodes = involvedDocs.stream()
                .map(doc -> GraphNode.builder()
                        .id(doc.getId())
                        .title(doc.getTitle())
                        .status(doc.getStatus())
                        .trustLevel(mapTrustLevel(doc.getStatus()))
                        .category(doc.getCategory())
                        .docType("personal")
                        .edgeCount(edgeCountMap.getOrDefault(doc.getId(), 0))
                        .build())
                .collect(Collectors.toList());

        // 去重边
        Set<String> seenEdges = new HashSet<>();
        List<GraphEdge> uniqueEdges = new ArrayList<>();
        for (KbDocEdge e : allEdges) {
            String key = e.getSrcDocId() + "-" + e.getDstDocId() + "-" + e.getRelation();
            if (seenEdges.contains(key)) continue;
            seenEdges.add(key);

            uniqueEdges.add(GraphEdge.builder()
                    .source(e.getSrcDocId())
                    .target(e.getDstDocId())
                    .relation(e.getRelation())
                    .weight(getRelationWeight(e.getRelation()))
                    .sourceType(e.getSource())
                    .build());
        }

        return Result.ok(new SubgraphResponse(docId, nodes, uniqueEdges));
    }

    // ==================== P3: 手动关联 ====================

    @Operation(summary = "手动关联两篇文档")
    @PostMapping("/link")
    public Result<?> manualLink(@RequestBody ManualLinkRequest req) {
        Long userId = getCurrentUserId();
        graphLinker.manualLink(req.getSrcDocId(), req.getDstDocId(), req.getRelation(), userId);
        return Result.ok();
    }

    @Operation(summary = "断开关联")
    @DeleteMapping("/unlink/{edgeId}")
    public Result<?> unlink(@PathVariable Long edgeId) {
        graphLinker.unlink(edgeId);
        return Result.ok();
    }

    // ==================== 内部 ====================

    private Long getCurrentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof Long ? (Long) principal : 1L;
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

    private double getRelationWeight(String relation) {
        if (relation == null) return 0.3;
        return switch (relation) {
            case "supersedes" -> 0.9;
            case "references" -> 0.7;
            case "part_of" -> 0.6;
            case "related_to" -> 0.4;
            case "contradicts" -> 0.3;
            default -> 0.3;
        };
    }

    // ==================== 请求体 ====================

    public static class ManualLinkRequest {
        private Long srcDocId;
        private Long dstDocId;
        private String relation;

        public Long getSrcDocId() { return srcDocId; }
        public void setSrcDocId(Long srcDocId) { this.srcDocId = srcDocId; }
        public Long getDstDocId() { return dstDocId; }
        public void setDstDocId(Long dstDocId) { this.dstDocId = dstDocId; }
        public String getRelation() { return relation; }
        public void setRelation(String relation) { this.relation = relation; }
    }
}
