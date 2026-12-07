package com.oh.knowledgehub.service.memory;

import com.oh.knowledgehub.entity.AiMessage;
import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.service.ConversationStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 滚动摘要服务 — 对指定 session 增量更新摘要
 *
 * <p>由 MemoryTrigger.notifyTurn() 每 N 轮触发，取最近对话 + 上一次摘要，
 * 调轻量 LLM 合并更新后写入 t_ai_session.summary。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RollingSummaryService {

    private final ConversationStore conversationStore;
    private final LlmClient claudeClient;

    /**
     * 对指定 session 做滚动摘要（增量更新）
     *
     * @param sessionId 会话 ID
     */
    public void rollingSummary(Long sessionId) {
        try {
            // 幂等检查：最近 1 小时内更新过摘要则跳过
            AiSession sess = conversationStore.getSession(sessionId);
            if (sess != null && sess.getUpdatedAt() != null
                    && sess.getUpdatedAt().isAfter(LocalDateTime.now().minusHours(1))) {
                log.debug("[Memory] Rolling summary skipped (updated within 1h): session={}", sessionId);
                return;
            }

            List<AiMessage> messages = conversationStore.getSessionMessages(sessionId);
            if (messages == null || messages.size() < 2) return;

            // 取最近 10 轮对话（20 条消息）
            int start = Math.max(0, messages.size() - 20);
            String recentConversation = messages.subList(start, messages.size()).stream()
                    .map(m -> (m.getRole().equals("USER") ? "用户" : "助手") + ": " + m.getContent())
                    .collect(Collectors.joining("\n"));

            AiSession session = conversationStore.getSession(sessionId);
            String prevSummary = session != null ? session.getSummary() : "";

            String prompt = (prevSummary != null && !prevSummary.isBlank())
                    ? "以下是用户和 AI 助手的近期对话。请结合已有的摘要，更新为最新的对话摘要。"
                    + "\n\n已有摘要：\n" + prevSummary
                    + "\n\n近期对话：\n" + recentConversation
                    + "\n\n请按以下格式输出更新后的摘要：\n"
                    + "## 用户档案\n- 身份、职业、技术栈、偏好等稳定信息\n\n"
                    + "## 用户状态\n- 身体状态（睡眠、运动、健康）\n"
                    + "- 近期生活事件、情绪变化\n\n"
                    + "## 工作讨论\n- 最近关注的主题、重要决策\n\n"
                    + "## 重要事实\n- 一行一条，可提取为原子事实\n\n"
                    + "保持已有信息，合并新增内容。总共不超过 400 字。"
                    : "请为以下对话生成一份摘要，按以下格式输出：\n"
                    + "## 用户档案\n- 身份、职业、技术栈、偏好\n\n"
                    + "## 用户状态\n- 身体状态、近期生活事件\n\n"
                    + "## 工作讨论\n- 核心主题和决策\n\n"
                    + "## 重要事实\n- 可提取为原子事实的内容，一行一条\n\n"
                    + "总共不超过 400 字。\n\n"
                    + recentConversation;

            String summary = claudeClient.lightChatSync(
                    "你是一个对话摘要生成器，输出简洁、准确。", prompt);

            if (summary != null && !summary.isBlank()) {
                conversationStore.updateSessionSummary(sessionId, summary.trim());
                log.debug("[Memory] Rolling summary updated for session={}", sessionId);
            }
        } catch (Exception e) {
            log.warn("[Memory] Rolling summary failed for session={}: {}", sessionId, e.getMessage());
        }
    }
}
