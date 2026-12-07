package com.oh.knowledgehub.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.oh.knowledgehub.entity.AiMessage;
import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.enums.ChatMode;
import com.oh.knowledgehub.mapper.AiMessageMapper;
import com.oh.knowledgehub.mapper.AiSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 对话存储服务 — 原始对话永不丢失
 */
@Service
@RequiredArgsConstructor
public class ConversationStore {

    private final AiSessionMapper sessionMapper;
    private final AiMessageMapper messageMapper;

    @Transactional
    public AiSession createSession(Long userId, String mode, Long projectId) {
        AiSession session = new AiSession();
        session.setUserId(userId);
        session.setMode(com.oh.knowledgehub.enums.ChatMode.valueOf(mode));
        session.setProjectId(projectId);
        session.setStatus("ACTIVE");
        session.setTotalTokens(0L);
        session.setTitle("新对话");
        session.setLastActiveAt(LocalDateTime.now());
        sessionMapper.insert(session);
        return session;
    }

    @Transactional
    public AiMessage storeMessage(Long sessionId, String role, String content, Integer seq) {
        AiMessage msg = new AiMessage();
        msg.setSessionId(sessionId);
        msg.setRole(role);
        msg.setContent(content);
        msg.setSeq(seq);
        msg.setTokenCount((int) estimateTokens(content));
        messageMapper.insert(msg);

        // 更新会话活跃时间
        sessionMapper.touchLastActive(sessionId, LocalDateTime.now());
        return msg;
    }

    @Transactional
    public AiMessage storeUserMessage(Long sessionId, String content, Integer seq) {
        return storeUserMessage(sessionId, content, null, seq);
    }

    @Transactional
    public AiMessage storeUserMessage(Long sessionId, String content, String imageUrls, Integer seq) {
        AiMessage msg = storeMessage(sessionId, "USER", content, seq);
        if (imageUrls != null && !imageUrls.isBlank()) {
            msg.setImageUrls(imageUrls);
            messageMapper.updateById(msg);
        }
        return msg;
    }

    @Transactional
    public AiMessage storeAssistantMessage(Long sessionId, String content, Integer seq) {
        AiMessage msg = storeMessage(sessionId, "ASSISTANT", content, seq);
        // 累计 token
        sessionMapper.incrementTokens(sessionId, estimateTokens(content));
        return msg;
    }

    public List<AiMessage> getSessionMessages(Long sessionId) {
        return messageMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiMessage>()
                        .eq(AiMessage::getSessionId, sessionId)
                        .orderByAsc(AiMessage::getSeq)
        );
    }

    public AiSession getSession(Long sessionId) {
        return sessionMapper.selectById(sessionId);
    }

    public void updateSessionTitle(Long sessionId, String title) {
        sessionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .set(AiSession::getTitle, title));
    }

    public void updateSessionSummary(Long sessionId, String summary) {
        sessionMapper.update(null, new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .set(AiSession::getSummary, summary)
                .set(AiSession::getUpdatedAt, LocalDateTime.now()));
    }

    public void updatePinned(Long sessionId, boolean pinned) {
        sessionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .set(AiSession::getPinned, pinned));
    }

    public List<AiSession> listSessions(Long userId) {
        List<AiSession> sessions = sessionMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getUserId, userId)
                        .orderByDesc(AiSession::getLastActiveAt)
        );
        // 自动命名：无标题且有消息的会话，用第一条用户消息做标题
        for (AiSession s : sessions) {
            if (s.getTitle() == null || "新对话".equals(s.getTitle())) {
                List<AiMessage> msgs = messageMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiMessage>()
                                .eq(AiMessage::getSessionId, s.getId())
                                .eq(AiMessage::getRole, "USER")
                                .orderByAsc(AiMessage::getSeq)
                                .last("LIMIT 1")
                );
                if (!msgs.isEmpty()) {
                    String content = msgs.get(0).getContent();
                    String title = content.length() > 25 ? content.substring(0, 25) + "..." : content;
                    s.setTitle(title);
                    // 持久化保存
                    sessionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiSession>()
                            .eq(AiSession::getId, s.getId())
                            .set(AiSession::getTitle, title));
                }
            }
        }
        return sessions;
    }

    /**
     * 删除最新一轮对话：从最后一条 USER 消息开始，删掉它及之后所有消息
     */
    @Transactional
    public void deleteLastRound(Long sessionId) {
        List<AiMessage> messages = getSessionMessages(sessionId);
        for (int i = messages.size() - 1; i >= 0; i--) {
            if ("USER".equals(messages.get(i).getRole())) {
                Integer startSeq = messages.get(i).getSeq();
                messageMapper.delete(new LambdaQueryWrapper<AiMessage>()
                        .eq(AiMessage::getSessionId, sessionId)
                        .ge(AiMessage::getSeq, startSeq));
                return;
            }
        }
    }

    /**
     * 删除整个会话及其所有消息
     */
    @Transactional
    public void deleteSession(Long sessionId) {
        messageMapper.delete(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId));
        sessionMapper.deleteById(sessionId);
    }

    /**
     * 简单 token 估算（中文约 1.5 字/token，英文约 4 字/token）
     */
    private long estimateTokens(String text) {
        if (text == null) return 0;
        int chinese = 0, ascii = 0;
        for (char c : text.toCharArray()) {
            if (Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS) {
                chinese++;
            } else if (c < 128) {
                ascii++;
            }
        }
        return Math.max(1, (long) (chinese / 1.5 + ascii / 4.0));
    }

    /**
     * 原子递增轮次计数并返回新值（乐观锁：UPDATE turn_count = turn_count + 1 WHERE id = ?）
     */
    @Transactional
    public int incrementTurnCount(Long sessionId) {
        AiSession session = sessionMapper.selectById(sessionId);
        if (session == null) return 0;

        LambdaUpdateWrapper<AiSession> wrapper = new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .setSql("turn_count = turn_count + 1");
        sessionMapper.update(null, wrapper);

        session = sessionMapper.selectById(sessionId);
        return session.getTurnCount() != null ? session.getTurnCount() : 0;
    }

    public int refreshTimestampsForSummarized(Long userId) {
        LambdaUpdateWrapper<AiSession> wrapper = new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getUserId, userId)
                .isNotNull(AiSession::getSummary)
                .ne(AiSession::getSummary, "")
                .set(AiSession::getUpdatedAt, LocalDateTime.now());
        return sessionMapper.update(null, wrapper);
    }
}
