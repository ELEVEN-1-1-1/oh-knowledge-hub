package com.oh.knowledgehub.service.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.entity.MemoryFact;
import com.oh.knowledgehub.entity.SessionSnapshot;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.AiSessionMapper;
import com.oh.knowledgehub.mapper.MemoryFactMapper;
import com.oh.knowledgehub.mapper.SessionSnapshotMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FactExtractService {

    private final AiSessionMapper sessionMapper;//读写 t_ai_session 表，查用户有哪些 session
    private final SessionSnapshotMapper snapshotMapper;//读写 t_session_snapshot 表，存上次处理时的摘要副本，用于 diff
    private final MemoryFactMapper factMapper;//读写 t_memory_fact 表，存提取出来的元事实
    private final LlmClient claudeClient;//调 Claude 模型，用来对比两版摘要、提取新事实
    private final ObjectMapper objectMapper;//把 LLM 返回的 JSON 字符串解析成 Java 对象

    public void extractFacts(Long userId) {
        //查所有有摘要的 session（不管状态、不管哪天）
        List<AiSession> sessionsWithSummary = sessionMapper.selectList(
                new LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getUserId, userId)
                        
                        .isNotNull(AiSession::getSummary)
                        .ne(AiSession::getSummary, "")
        );
        if (sessionsWithSummary.isEmpty()) return;
        for (AiSession session : sessionsWithSummary) {
            extractOne(session, userId);
        }
    }

    private void extractOne(AiSession session, Long userId) {
        Long sessionId = session.getId();
        SessionSnapshot snap = snapshotMapper.selectById(sessionId);
        String lastSummary = (snap != null) ? snap.getLastSummary() : "";
        String currentSummary = session.getSummary() != null ? session.getSummary() : "";


        if (lastSummary.equals(currentSummary)) return;

        List<ExtractedFact> newFacts = extractNewFacts(lastSummary, currentSummary);
        if (!newFacts.isEmpty()) {
            int inserted = 0;
            for (ExtractedFact ef : newFacts) {
                long exists = factMapper.selectCount(
                        new LambdaQueryWrapper<MemoryFact>()
                                .eq(MemoryFact::getUserId, userId)
                                
                                .eq(MemoryFact::getFact, ef.fact));
                if (exists == 0) {
                    MemoryFact fact = new MemoryFact();
                    fact.setUserId(userId);
                    fact.setFact(ef.fact);
                    fact.setTags(ef.tags != null ? String.join(",", ef.tags) : null);
                    fact.setSourceSession(sessionId);
                    fact.setPinned(0);
                    factMapper.insert(fact);
                    inserted++;
                }
            }
            log.info("[Memory] Extracted {} new facts for session={} (inserted={})",
                    newFacts.size(), sessionId, inserted);
        }

        if (snap == null) {
            snap = new SessionSnapshot();
            snap.setSessionId(sessionId);
            snap.setUserId(userId);
            snap.setLastSummary(currentSummary);
            snapshotMapper.insert(snap);
        } else {
            snap.setLastSummary(currentSummary);
            snapshotMapper.updateById(snap);
        }
    }

    private List<ExtractedFact> extractNewFacts(String lastSummary, String currentSummary) {
        String prompt = "你正在对比一个对话会话的两版摘要。"
                + "第一版是上次记录的，第二版是当前最新的。\n"
                + "请找出第二版中新增的事实信息。\n"
                + "只提取确定的、原子性的事实。\n"
                + "如果没有任何新增事实，返回空数组。\n\n"
                + "输出 JSON 格式（严格遵循，不要包含其他文字）：\n"
                + "{\"facts\":[{\"fact\":\"原子事实\",\"tags\":[\"标签1\",\"标签2\"]}]}\n\n"
                + "第一版摘要：\n" + (lastSummary.isEmpty() ? "（空）" : lastSummary) + "\n\n"
                + "第二版摘要：\n" + currentSummary;

        try {
            String response = claudeClient.lightChatSync(
                    "你是一个精确的事实提取器，只输出 JSON。", prompt);
            if (response == null || response.isBlank()) {
                return Collections.emptyList();
            }
            response = response.trim();
            if (response.startsWith("```")) {
                int start = response.indexOf('\n');
                int end = response.lastIndexOf("```");
                if (start > 0 && end > start) {
                    response = response.substring(start, end).trim();
                }
            }
            Map<String, List<ExtractedFact>> result = objectMapper.readValue(
                    response, new TypeReference<Map<String, List<ExtractedFact>>>() {});
            List<ExtractedFact> facts = result.get("facts");
            return facts != null ? facts : Collections.emptyList();
        } catch (Exception e) {
            log.warn("[Memory] Fact extraction LLM call failed: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private static class ExtractedFact {
        public String fact;
        public List<String> tags;
    }
}
