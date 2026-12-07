package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.ScoreWeight;
import com.oh.knowledgehub.service.ScoreOptimizerService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 个人数仓：权重拟合接口
 */
@RestController
@RequestMapping("/score/optimize")
@RequiredArgsConstructor
public class ScoreOptimizerController {

    private final ScoreOptimizerService optimizerService;

    /** 预览拟合结果（样本 < 30 不落库） */
    @GetMapping("/preview")
    public Result<Map<String, Object>> preview() {
        return Result.ok(optimizerService.preview());
    }

    /** 应用拟合权重（写入新版本并激活，可回滚） */
    @PostMapping("/apply")
    public Result<Map<String, Object>> apply() {
        return Result.ok(optimizerService.apply());
    }

    /** 权重版本历史 */
    @GetMapping("/versions")
    public Result<List<ScoreWeight>> versions() {
        return Result.ok(optimizerService.versions());
    }

    /** 当前生效权重 */
    @GetMapping("/current")
    public Result<Map<String, Double>> current() {
        return Result.ok(optimizerService.currentWeights());
    }
}
