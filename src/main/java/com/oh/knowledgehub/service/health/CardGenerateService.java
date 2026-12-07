package com.oh.knowledgehub.service.health;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

/**
 * 基于当天的身体数据 + 日记提取结果，调用 LLM 生成每日状态卡片。
 * <p>卡片同时保存为本地 Markdown 文件和知识库文档（Area/Health）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CardGenerateService {

    private static final String CARDS_DIR = "data/daily_cards";

    private final HealthDailyMapper healthDailyMapper;
    private final KbPersonalDocMapper docMapper;
    private final LlmClient llmClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 为指定日期生成每日卡片
     */
    public String generate(LocalDate date, Long userId) {
        HealthDaily hd = healthDailyMapper.findByDate(userId, date);
        if (hd == null) {
            log.info("[CardGen] {} 无健康数据记录，跳过", date);
            return null;
        }

        // 1. 读取系统提示
        String systemPrompt = loadPrompt("prompts/daily-card-system.txt");
        // 2. 构建用户提示（填数据）
        String userPrompt = buildUserPrompt(hd);

        log.info("[CardGen] 开始生成 {} 的每日卡片", date);
        String card = llmClient.chatSync(systemPrompt, userPrompt);

        if (card == null || card.isBlank()) {
            log.warn("[CardGen] {} 卡片生成为空", date);
            return null;
        }

        // 3. 保存到文件
        Path dir = Path.of(CARDS_DIR);
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(date + ".md"), card);
        } catch (IOException e) {
            log.error("[CardGen] 写入文件失败: {}", e.getMessage());
            return null;
        }

        // 4. 入库到知识库（Area/Health，去重）
        String docTitle = "健康日报 " + date;
        long existingCount = docMapper.selectCount(
                new LambdaQueryWrapper<KbPersonalDoc>()
                        .eq(KbPersonalDoc::getUserId, userId)
                        .eq(KbPersonalDoc::getTitle, docTitle)
        );
        if (existingCount == 0) {
            KbPersonalDoc doc = new KbPersonalDoc();
            doc.setUserId(userId);
            doc.setTitle(docTitle);
            doc.setContentMd(card);
            doc.setSummary(buildSummary(hd));
            doc.setTags("健康卡片,身体叙事," + date);
            doc.setCategory("Area/Health");
            doc.setStatus("PUBLISHED");
            doc.setSourceSessionId(-1L);
            docMapper.insert(doc);
            log.info("[CardGen] {} 已入库知识库, docId={}", date, doc.getId());
        } else {
            log.info("[CardGen] {} 知识库文档已存在，跳过入库", date);
        }

        // 5. 标记已生成
        hd.setCardGenerated(true);
        healthDailyMapper.updateById(hd);

        log.info("[CardGen] {} 卡片已保存", date);
        return card;
    }

    private String buildUserPrompt(HealthDaily hd) {
        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下数据和分析要求，生成一张每日状态卡片。\n\n");

        // 身体数据
        sb.append("### 身体数据（当天）\n");
        sb.append("- 睡眠评分：").append(hd.getSleepScore() != null ? hd.getSleepScore() : "暂无").append("（满分100）\n");
        if (hd.getSleepSecs() != null) {
            sb.append("- 睡眠时长：").append(String.format("%.1f", hd.getSleepSecs() / 3600.0)).append(" 小时\n");
        } else {
            sb.append("- 睡眠时长：暂无\n");
        }
        sb.append("- 静息心率：").append(hd.getRestingHr() != null ? hd.getRestingHr() : "暂无").append(" bpm\n");
        sb.append("- 步数：").append(hd.getSteps() != null ? hd.getSteps() : "暂无").append(" 步\n");

        // 历史基线
        Double baselineHr = healthDailyMapper.calcBaselineRestingHr(1L);
        Double baselineSleep = healthDailyMapper.calcBaselineSleepScore(1L);
        sb.append("\n### 历史基线（参考）\n");
        sb.append("- 静息心率基线：").append(baselineHr != null ? String.format("%.0f", baselineHr) : "暂无").append(" bpm\n");
        sb.append("- 睡眠评分基线：").append(baselineSleep != null ? String.format("%.0f", baselineSleep) : "暂无").append("\n");

        // 日记提取结果（如果有的话）
        if (hd.getPressure() != null || hd.getEmotion() != null) {
            sb.append("\n### 日记心理状态（LLM 提取）\n");
            if (hd.getPressure() != null) sb.append("- 主观压力：").append(hd.getPressure()).append("/5\n");
            if (hd.getEmotion() != null) sb.append("- 情绪：").append(hd.getEmotion()).append("\n");
            if (hd.getAttribution() != null) sb.append("- 归因：").append(hd.getAttribution()).append("\n");
        }

        sb.append("\n### 输出格式（严格按以下 Markdown 模板）\n");
        sb.append("\n■ 身体状态：{结论}\n依据：{列举 1-2 条关键数据支撑}\n\n");
        sb.append("■ 心理承受状态：{主观压力 + 情绪倾向 + 体力信号交叉判断}\n\n");
        sb.append("■ 对照\n{主观压力与生理数据的一致性或分歧}\n\n");
        sb.append("■ 关联事件\n- {事件}\n\n");
        sb.append("■ 注意\n{一条基于数据的状态描述，不出现'建议''应该'字样}\n");

        return sb.toString();
    }

    private String loadPrompt(String path) {
        try {
            return Files.readString(Path.of(path));
        } catch (IOException e) {
            return "你是一个健康与心理状态分析助手。输出格式严格遵循用户提供的模板。";
        }
    }

    private String buildSummary(HealthDaily hd) {
        StringBuilder sb = new StringBuilder();
        if (hd.getRestingHr() != null) sb.append("静息心率 ").append(hd.getRestingHr()).append("bpm");
        if (hd.getSleepSecs() != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("睡眠 ").append(String.format("%.1f", hd.getSleepSecs() / 3600.0)).append("h");
        }
        if (hd.getSleepScore() != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("评分 ").append(Math.round(hd.getSleepScore()));
        }
        if (hd.getPressure() != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("压力 ").append(hd.getPressure()).append("/5");
        }
        if (hd.getEmotion() != null && !hd.getEmotion().isBlank()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(hd.getEmotion());
        }
        return sb.length() > 0 ? sb.toString() : "健康日报";
    }
}
