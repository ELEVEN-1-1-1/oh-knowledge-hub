package com.oh.knowledgehub.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.DocMeta;
import com.oh.knowledgehub.entity.ScoreFeedback;
import com.oh.knowledgehub.entity.ScoreWeight;
import com.oh.knowledgehub.mapper.DocMetaMapper;
import com.oh.knowledgehub.mapper.ScoreFeedbackMapper;
import com.oh.knowledgehub.mapper.ScoreWeightMapper;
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
 * 个人数仓：权重拟合优化（显式监督信号 → 维度权重）
 *
 * <p>训练样本 = (维度向量, 理想分数)，带约束线性回归（w ≥ 0, Σw = 1）。
 * 样本 < 10 不拟合；10~30 仅预览；&gt; 30 用户确认后切换。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScoreOptimizerService {

    private static final int PREVIEW_THRESHOLD = 10;
    private static final int SWITCH_THRESHOLD = 30;
    /** 样本时间衰减：超过 120 天的样本权重折半 */
    private static final long HALF_LIFE_DAYS = 120;

    private final ScoreFeedbackMapper feedbackMapper;
    private final DocMetaMapper docMetaMapper;
    private final ScoreWeightMapper weightMapper;
    private final ObjectMapper objectMapper;

    // ==================== 训练数据提取 ====================

    /**
     * 提取 (维度向量 → 理想分数) 训练样本。
     * 过滤：无理想分、维度缺失、理想分填写时间距评估过久。
     */
    public List<TrainingSample> collectSamples() {
        List<ScoreFeedback> ideals = feedbackMapper.selectList(
                new LambdaQueryWrapper<ScoreFeedback>()
                        .eq(ScoreFeedback::getField, "ideal")
                        .orderByAsc(ScoreFeedback::getCreatedAt));

        List<TrainingSample> samples = new ArrayList<>();
        for (ScoreFeedback fb : ideals) {
            DocMeta meta = docMetaMapper.selectOne(
                    new LambdaQueryWrapper<DocMeta>().eq(DocMeta::getDocId, fb.getDocId()));
            if (meta == null) continue;
            if (meta.getIdealScore() == null) continue;

            Map<String, Double> breakdown = parseBreakdown(meta.getScoreBreakdown());
            if (breakdown.isEmpty()) continue;
            // 缺失维度（置信度 0）样本剔除
            boolean missing = false;
            for (String dim : EvaluatorService.DIMENSIONS) {
                if (!breakdown.containsKey(dim)) { missing = true; break; }
            }
            if (missing) continue;

            // 理想分填写时间 vs 评估时间间隔过大则剔除（知识会过期）
            if (fb.getCreatedAt() != null && meta.getCreatedAt() != null) {
                long days = Duration.between(meta.getCreatedAt(), fb.getCreatedAt()).toDays();
                if (days > 180) continue;
            }

            samples.add(new TrainingSample(meta.getDocId(),
                    breakdown, meta.getIdealScore().doubleValue(), fb.getCreatedAt()));
        }
        return samples;
    }

    // ==================== 带约束线性回归 ====================

    /**
     * 拟合权重：非负最小二乘 + 归一化。
     * 用简单的坐标下降实现（避免引入额外依赖），目标最小化加权 MSE。
     */
    public FitResult fit(List<TrainingSample> samples) {
        if (samples.size() < PREVIEW_THRESHOLD) {
            return new FitResult(null, -1, samples.size(), false);
        }
        int n = samples.size();
        int d = EvaluatorService.DIMENSIONS.size();

        // 样本时间衰减权重
        double[] sampleW = new double[n];
        double wSum = 0;
        for (int i = 0; i < n; i++) {
            double decay = 1.0;
            if (samples.get(i).createdAt() != null) {
                long days = Duration.between(samples.get(i).createdAt(), LocalDateTime.now()).toDays();
                if (days > 0) decay = Math.pow(0.5, days / HALF_LIFE_DAYS);
            }
            sampleW[i] = decay;
            wSum += decay;
        }
        for (int i = 0; i < n; i++) sampleW[i] /= wSum;

        // 坐标下降拟合非负权重（无截距）
        double[] w = new double[d];
        Arrays.fill(w, 1.0 / d);
        double lr = 0.05;
        for (int iter = 0; iter < 2000; iter++) {
            double grad = 0;
            for (int j = 0; j < d; j++) {
                grad = 0;
                for (int i = 0; i < n; i++) {
                    double pred = predict(samples.get(i).features(), w);
                    grad += sampleW[i] * (pred - samples.get(i).ideal()) * samples.get(i).features().get(j);
                }
                w[j] -= lr * grad;
                if (w[j] < 0) w[j] = 0;
            }
            // 归一化
            double sum = 0;
            for (double v : w) sum += v;
            if (sum > 1e-12) for (int j = 0; j < d; j++) w[j] /= sum;
        }

        double mse = mse(samples, w);
        return new FitResult(w, mse, n, n >= SWITCH_THRESHOLD);
    }

    private double predict(Map<String, Double> features, double[] w) {
        double pred = 0;
        int i = 0;
        for (String dim : EvaluatorService.DIMENSIONS) {
            pred += features.getOrDefault(dim, 0.0) * w[i++];
        }
        return pred;
    }

    private double mse(List<TrainingSample> samples, double[] w) {
        double sum = 0;
        for (TrainingSample s : samples) {
            double err = predict(s.features(), w) - s.ideal();
            sum += err * err;
        }
        return sum / samples.size();
    }

    // ==================== 版本管理 ====================

    /** 预览拟合结果（不落库） */
    public Map<String, Object> preview() {
        List<TrainingSample> samples = collectSamples();
        FitResult fit = fit(samples);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sampleCount", samples.size());
        out.put("ready", fit.ready());
        if (fit.weights() != null) {
            Map<String, Double> wMap = new LinkedHashMap<>();
            int i = 0;
            for (String dim : EvaluatorService.DIMENSIONS) {
                wMap.put(dim, round4(fit.weights()[i++]));
            }
            out.put("fittedWeights", wMap);
            out.put("mse", round4(fit.mse()));
            out.put("currentWeights", EvaluatorService.DEFAULT_WEIGHTS);
        } else {
            out.put("message", "样本不足 " + PREVIEW_THRESHOLD + " 条，暂不拟合");
        }
        return out;
    }

    /** 切换权重（写入新版本并激活） */
    @Transactional
    public Map<String, Object> apply() {
        List<TrainingSample> samples = collectSamples();
        FitResult fit = fit(samples);
        if (!fit.ready() || fit.weights() == null) {
            throw new IllegalStateException("样本不足 " + SWITCH_THRESHOLD + " 条，不能切换");
        }

        // 旧版本全部置非激活
        List<ScoreWeight> all = weightMapper.selectList(null);
        for (ScoreWeight sw : all) {
            if (sw.getActive() != null && sw.getActive() == 1) {
                sw.setActive(0);
                weightMapper.updateById(sw);
            }
        }

        ScoreWeight nw = new ScoreWeight();
        int nextVersion = all.stream().mapToInt(ScoreWeight::getVersion).max().orElse(0) + 1;
        nw.setVersion(nextVersion);
        Map<String, Double> wMap = new LinkedHashMap<>();
        int i = 0;
        for (String dim : EvaluatorService.DIMENSIONS) {
            wMap.put(dim, round4(fit.weights()[i++]));
        }
        try {
            nw.setWeights(objectMapper.writeValueAsString(wMap));
        } catch (Exception e) {
            nw.setWeights("{}");
        }
        nw.setSampleCnt(samples.size());
        nw.setMse(BigDecimal.valueOf(round4(fit.mse())));
        nw.setActive(1);
        weightMapper.insert(nw);

        log.info("Score weights switched to version {}: {} (samples={}, mse={})",
                nextVersion, nw.getWeights(), samples.size(), nw.getMse());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("version", nextVersion);
        out.put("weights", wMap);
        out.put("mse", round4(fit.mse()));
        out.put("sampleCount", samples.size());
        return out;
    }

    /** 历史版本列表 */
    public List<ScoreWeight> versions() {
        return weightMapper.selectList(
                new LambdaQueryWrapper<ScoreWeight>().orderByDesc(ScoreWeight::getVersion));
    }

    /** 当前生效权重 */
    public Map<String, Double> currentWeights() {
        ScoreWeight active = weightMapper.selectOne(
                new LambdaQueryWrapper<ScoreWeight>().eq(ScoreWeight::getActive, 1)
                        .orderByDesc(ScoreWeight::getVersion).last("LIMIT 1"));
        if (active == null) return EvaluatorService.DEFAULT_WEIGHTS;
        return parseWeights(active.getWeights());
    }

    private Map<String, Double> parseWeights(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return EvaluatorService.DEFAULT_WEIGHTS;
        }
    }

    private Map<String, Double> parseBreakdown(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private double round4(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    // ==================== 数据结构 ====================

    public record TrainingSample(Long docId, Map<String, Double> features,
                                 double ideal, LocalDateTime createdAt) {}

    public record FitResult(double[] weights, double mse, int sampleCount, boolean ready) {}
}
