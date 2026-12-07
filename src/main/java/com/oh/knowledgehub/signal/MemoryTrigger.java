package com.oh.knowledgehub.signal;

import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.service.ConversationStore;
import com.oh.knowledgehub.service.memory.FileCompileService;
import com.oh.knowledgehub.service.memory.RollingSummaryService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class MemoryTrigger {

    private final FileCompileService fileCompileService;
    private final RollingSummaryService rollingSummaryService;
    private final ConversationStore conversationStore;

    private static final int TURNS_PER_COMPILE = 5;

    @PostConstruct
    public void recoverOnStartup() {
        try {
            // 补跑「有轮次但缺摘要」的会话（原先按 lastActiveAt/status 过滤几乎不命中）
            List<AiSession> sessions = conversationStore.listSessions(1L);
            int recovered = 0;
            for (AiSession s : sessions) {
                int count = s.getTurnCount() != null ? s.getTurnCount() : 0;
                if (count >= TURNS_PER_COMPILE
                        && (s.getSummary() == null || s.getSummary().isBlank())) {
                    log.info("[Memory] Recovery: running rollingSummary for session={} (turns={})", s.getId(), count);
                    rollingSummaryService.rollingSummary(s.getId());
                    recovered++;
                }
            }
            if (recovered > 0) {
                log.info("[Memory] Recovery: patched {} unsummarized sessions", recovered);
            }
        } catch (Exception e) {
            log.warn("[Memory] Recovery failed: {}", e.getMessage());
        }
    }

    @Async
    public void notifyTurn(Long sessionId, Long userId) {
        int count = conversationStore.incrementTurnCount(sessionId);

        if (count % TURNS_PER_COMPILE == 0) {
            log.debug("[MemoryTrigger] notifyTurn threshold reached (count={}) for session={}", count, sessionId);
            rollingSummaryService.rollingSummary(sessionId);
            fileCompileService.compileTodayOnly(userId);
        }
        // 每日完整任务（extractFacts + compileAll）统一由 MemoryTickScheduler 定时触发，
        // 此处不再重复，避免两套每日任务各自去重
    }

    @Async
    public void notifySessionEnd(Long sessionId, Long userId) {
        AiSession session = conversationStore.getSession(sessionId);
        if (session == null) return;
        int count = session.getTurnCount() != null ? session.getTurnCount() : 0;
        if (count == 0) return;

        log.debug("[MemoryTrigger] notifySessionEnd for session={} ({} turns)", sessionId, count);
        rollingSummaryService.rollingSummary(sessionId);
        fileCompileService.compileTodayOnly(userId);
    }

    /** 一次性修复：遍历所有超 5 轮但缺少摘要的 session，补跑滚动摘要 */
    public int repairMissingSummaries() {
        List<AiSession> all = conversationStore.listSessions(1L);
        int repaired = 0;
        for (AiSession s : all) {
            int count = s.getTurnCount() != null ? s.getTurnCount() : 0;
            if (count >= TURNS_PER_COMPILE && (s.getSummary() == null || s.getSummary().isBlank())) {
                log.info("[Memory] Repair: session={}, turns={}", s.getId(), count);
                rollingSummaryService.rollingSummary(s.getId());
                repaired++;
            }
        }
        // 确保所有有摘要的 session 的 updated_at 被刷新，让 compileAll 能读到
        int timestampUpdated = conversationStore.refreshTimestampsForSummarized(1L);
        log.info("[Memory] Repair: patched {} sessions, refreshed {} timestamps", repaired, timestampUpdated);
        if (repaired > 0 || timestampUpdated > 0) {
            fileCompileService.compileAll(1L);
        }
        return repaired;
    }
}
