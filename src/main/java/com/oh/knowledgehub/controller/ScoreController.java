package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.DocMeta;
import com.oh.knowledgehub.entity.ScoreFeedback;
import com.oh.knowledgehub.mapper.ScoreFeedbackMapper;
import com.oh.knowledgehub.service.EvaluatorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 个人数仓：评分接口（展示、修改、理想分、历史回灌）
 */
@RestController
@RequestMapping("/score")
@RequiredArgsConstructor
public class ScoreController {

    private final EvaluatorService evaluatorService;
    private final ScoreFeedbackMapper scoreFeedbackMapper;

    /** 查询文档评估明细 */
    @GetMapping("/{docId}")
    public Result<DocMeta> getMeta(@PathVariable("docId") Long docId) {
        DocMeta meta = evaluatorService.getMeta(docId);
        if (meta == null) return Result.fail("该文档尚未评估");
        return Result.ok(meta);
    }

    /** 修改总分（manual 覆盖） */
    @PutMapping("/{docId}/total")
    public Result<DocMeta> updateTotal(@PathVariable("docId") Long docId,
                                       @RequestBody Map<String, BigDecimal> body) {
        BigDecimal score = body.get("score");
        if (score == null) return Result.fail("score 不能为空");
        return Result.ok(evaluatorService.updateManualScore(docId, score));
    }

    /** 修改维度分（触发公式实时重算） */
    @PutMapping("/{docId}/dimension")
    public Result<DocMeta> updateDimension(@PathVariable("docId") Long docId,
                                           @RequestBody Map<String, Object> body) {
        String dimension = (String) body.get("dimension");
        BigDecimal value = new BigDecimal(String.valueOf(body.get("value")));
        if (dimension == null) return Result.fail("dimension 不能为空");
        return Result.ok(evaluatorService.updateDimensionScore(docId, dimension, value));
    }

    /** 填写理想分数（显式监督信号） */
    @PostMapping("/{docId}/ideal")
    public Result<DocMeta> updateIdeal(@PathVariable("docId") Long docId,
                                       @RequestBody Map<String, Object> body) {
        BigDecimal ideal = new BigDecimal(String.valueOf(body.get("idealScore")));
        String notes = body.get("notes") == null ? null : String.valueOf(body.get("notes"));
        return Result.ok(evaluatorService.updateIdealScore(docId, ideal, notes));
    }

    /** 分数修改历史 */
    @GetMapping("/{docId}/feedback")
    public Result<List<ScoreFeedback>> feedbackHistory(@PathVariable("docId") Long docId) {
        List<ScoreFeedback> list = scoreFeedbackMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ScoreFeedback>()
                        .eq(ScoreFeedback::getDocId, docId)
                        .orderByDesc(ScoreFeedback::getCreatedAt));
        return Result.ok(list);
    }

    /** 评估一篇文档（手动触发，幂等） */
    @PostMapping("/evaluate/{docId}")
    public Result<DocMeta> evaluateOne(@PathVariable("docId") Long docId) {
        return Result.ok(evaluatorService.evaluateById(docId));
    }

    /** 历史回灌：对现有知识库全量评估（幂等，可重跑） */
    @PostMapping("/rerun")
    public Result<Map<String, Object>> rerunHistorical() {
        return Result.ok(evaluatorService.rerunHistorical());
    }

    /** 行为埋点：点开并停留 > 10s = 弱正样本（停留时长秒） */
    @PostMapping("/{docId}/behavior")
    public Result<Void> behavior(@PathVariable("docId") Long docId,
                                 @RequestBody Map<String, Object> body) {
        String action = body.get("action") == null ? null : String.valueOf(body.get("action"));
        evaluatorService.recordBehavior(docId, action);
        return Result.ok();
    }

    /** 批量查询分数（列表页用）：body: {"docIds":[1,2,3]} → {docId: {score, stage, origin}} */
    @PostMapping("/batch")
    public Result<Map<Long, Map<String, Object>>> batchMeta(@RequestBody Map<String, List<Long>> body) {
        List<Long> docIds = body.getOrDefault("docIds", List.of());
        return Result.ok(evaluatorService.batchMeta(docIds));
    }
}
