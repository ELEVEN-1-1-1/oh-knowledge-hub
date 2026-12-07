package com.oh.knowledgehub.service.health;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;

/**
 * 基于健康状态 + 今日待办，调用 LLM 生成行程方案卡，入库 Project/日计划。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanCardGenerateService {

    private final HealthDailyMapper healthDailyMapper;
    private final KbPersonalDocMapper docMapper;
    private final LlmClient llmClient;

    public String generate(LocalDate date, Long userId) {
        HealthDaily hd = healthDailyMapper.findByDate(userId, date);
        if (hd == null || hd.getPlannedTasks() == null || hd.getPlannedTasks().isBlank()) {
            log.info("[PlanGen] {} 无待办数据，跳过", date);
            return null;
        }

        // 获取基线
        Double baselineHr = healthDailyMapper.calcBaselineRestingHr(userId);
        Double baselineSleep = healthDailyMapper.calcBaselineSleepScore(userId);

        // 构建系统提示
        String systemPrompt = """
            你是每日行程排布助手。你的任务是读取用户的健康状态信息和今日待办，
            生成一份适配当日身心状态的行程方案。

            规则：
            1. 高脑力任务优先安排在上午，仅在身体信号正常时保留。
            2. "恢复不足"的参考门限（满足任意一条即触发）：
               - 睡眠评分 < 70
               - 静息心率高于基线 5bpm 以上
               - 身体状态为"疲劳"或"透支"
               - 心理承受状态为"低承受"
            3. 触发恢复不足时，高脑力任务推迟到次日。
            4. 心理承受低时，取消新知识学习，仅保留放松活动。
            5. 放松任务单次不超过 2 小时，不晚于睡前 1 小时结束。
            6. 已推迟的任务必须标注：若明日状态仍不佳，顺延或降低任务量。
            7. 不编造用户待办列表之外的内容。
            8. 不出现"建议""应该""不建议"字样。用"适合""调整为""适合避免"替代。
            9. 输出格式严格遵循模板。

            ### 任务类型分类

            用户待办列表中：
            - 带 🕐 的为「硬期限」任务——不可推迟，只可调整时长和强度
            - 带 ⭐ 的为「习惯」任务——可缩减但不可跳过
            - 无标记的为「柔性」任务——可自由推迟

            硬期限任务优先于状态判断：即使当日状态差，硬期限任务也应保留。
            状态影响的是执行强度，不是执行与否。
            """;

        // 构建用户提示
        // 构建用户提示
        String userPrompt = buildUserPrompt(hd, baselineHr, baselineSleep, date, userId);

        log.info("[PlanGen] 开始生成 {} 的行程方案", date);
        String card = llmClient.chatSync(systemPrompt, userPrompt);

        if (card == null || card.isBlank()) {
            log.warn("[PlanGen] {} 行程方案生成为空", date);
            return null;
        }

        // 入库 Project/日计划
        String docTitle = "行程方案 " + date;
        long existing = docMapper.selectCount(
                new LambdaQueryWrapper<KbPersonalDoc>()
                        .eq(KbPersonalDoc::getUserId, userId)
                        .eq(KbPersonalDoc::getTitle, docTitle));
        KbPersonalDoc doc;
        if (existing > 0) {
            doc = docMapper.selectOne(
                    new LambdaQueryWrapper<KbPersonalDoc>()
                            .eq(KbPersonalDoc::getUserId, userId)
                            .eq(KbPersonalDoc::getTitle, docTitle));
            doc.setContentMd(card);
            docMapper.updateById(doc);
        } else {
            doc = new KbPersonalDoc();
            doc.setUserId(userId);
            doc.setTitle(docTitle);
            doc.setContentMd(card);
            doc.setSummary("行程方案");
            doc.setTags("行程方案,每日规划," + date);
            doc.setCategory("Project/日计划");
            doc.setStatus("PUBLISHED");
            doc.setSourceSessionId(-1L);
            docMapper.insert(doc);
        }

        log.info("[PlanGen] {} 行程方案已入库, docId={}", date, doc.getId());
        return card;
    }

    private String buildUserPrompt(HealthDaily hd, Double baselineHr, Double baselineSleep,
                                   LocalDate date, Long userId) {
        StringBuilder sb = new StringBuilder();

        // 1. 优先从健康卡读取状态结论
        String healthCardTitle = "健康日报 " + date;
        KbPersonalDoc healthCard = docMapper.selectOne(
                new LambdaQueryWrapper<KbPersonalDoc>()
                        .eq(KbPersonalDoc::getUserId, userId)
                        .eq(KbPersonalDoc::getTitle, healthCardTitle));

        String bodyState = null;
        String mindState = null;
        if (healthCard != null && healthCard.getContentMd() != null) {
            bodyState = extractField(healthCard.getContentMd(), "身体状态");
            mindState = extractField(healthCard.getContentMd(), "心理承受状态");
            log.info("[PlanGen] 从健康卡读取状态: body={}, mind={}", bodyState, mindState);
        }

        // 2. 健康卡无结论时，标注暂无
        if (bodyState == null) {
            bodyState = "暂无";
        }
        if (mindState == null) {
            mindState = "暂无";
        }

        // 3. 结构化状态信息
        sb.append("### 今日状态\n");
        sb.append("- 身体状态：").append(bodyState).append("\n");
        sb.append("- 心理承受：").append(mindState).append("\n");
        sb.append("- 来源：").append(healthCard != null ? "健康卡综合诊断" : "数据分析推算").append("\n");

        if (hd.getRestingHr() != null && baselineHr != null) {
            sb.append("- 静息心率基线差：").append(
                    hd.getRestingHr() > baselineHr ? "+" : "")
                    .append(hd.getRestingHr() - baselineHr).append(" bpm\n");
        }
        if (hd.getSleepScore() != null) {
            sb.append("- 睡眠评分：").append(Math.round(hd.getSleepScore()));
            if (baselineSleep != null) sb.append("（基线 ").append(Math.round(baselineSleep)).append("）");
            sb.append("\n");
        }
        if (hd.getPressure() != null) {
            sb.append("- 主观压力：").append(hd.getPressure()).append("/5\n");
        }
        if (hd.getEmotion() != null && !hd.getEmotion().isBlank()) {
            sb.append("- 情绪：").append(hd.getEmotion()).append("\n");
        }

        // 待办
        sb.append("\n### 今日待办\n");
        sb.append(hd.getPlannedTasks());

        // 输出格式
        sb.append("\n\n### 输出格式\n\n");
        sb.append("■ 状态判断\n{一句话总结}\n\n");
        sb.append("■ 今日行程\n\n上午：{任务}\n下午：{任务}\n晚上：{任务}\n\n");
        sb.append("已推迟：{任务}（{原因}。若明日状态仍不佳，顺延至后天或降低任务量）\n\n");
        sb.append("■ 注意\n{基于数据的状态提示，不出现\"建议\"\"应该\"字样}\n");

        return sb.toString();
    }

    /**
     * 从健康卡内容中提取指定字段值
     * 格式：■ 身体状态：疲劳
     */
    private String extractField(String content, String fieldName) {
        // 匹配 ■ 身体状态：疲劳 或 ■ 身体状态： 良好
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(
                "■ " + fieldName + "[：:]\\s*(.+?)(?:\\n|$)");
        java.util.regex.Matcher m = p.matcher(content);
        if (m.find()) {
            String val = m.group(1).trim();
            return val.isBlank() ? null : val;
        }
        return null;
    }
}
