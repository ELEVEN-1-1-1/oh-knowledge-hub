package com.oh.knowledgehub.service.curation;

import com.oh.knowledgehub.entity.AiMessage;
import com.oh.knowledgehub.mapper.AiMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 整编流水线 — Slice → Extract → Rewrite → 返回改写结果。
 * 不分类、不路由，由调用方决定去向。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurationPipeline {

    private final AiMessageMapper messageMapper;
    private final Slicer slicer;
    private final Extractor extractor;
    private final Rewriter rewriter;
    private final Router router;

    /**
     * 对单条消息提取，直接入个人库。
     */
    @Transactional
    public int[] runForMessage(Long messageId, Long userId) {
        AiMessage msg = messageMapper.selectById(messageId);
        if (msg == null) {
            log.warn("Message {} not found", messageId);
            return new int[]{0, 0};
        }

        List<Slicer.Slice> slices = slicer.slice(List.of(msg));
        List<Extractor.ExtractedItem> items = extractor.extract(slices);
        if (items.isEmpty()) return new int[]{0, 0};

        List<Rewriter.RewrittenItem> rewritten = rewriter.rewrite(items);
        int[] counts = confirmItems(rewritten, msg.getSessionId(), userId, true, false);
        log.info("Message {}: ingested {} items to personal", messageId, counts[0]);
        return new int[]{counts[0], 0};
    }

    /**
     * 对整个会话提取，返回改写结果（不入库），让前端展示给用户选择。
     */
    @Transactional
    public List<Rewriter.RewrittenItem> extractSession(Long sessionId, Long userId) {
        List<AiMessage> messages = messageMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiMessage>()
                        .eq(AiMessage::getSessionId, sessionId)
                        .orderByAsc(AiMessage::getSeq));
        if (messages.isEmpty()) return List.of();

        List<Slicer.Slice> slices = slicer.slice(messages);
        List<Extractor.ExtractedItem> items = extractor.extract(slices);
        if (items.isEmpty()) return List.of();

        return rewriter.rewrite(items);
    }

    /**
     * 将用户勾选确认的条目入库。返回 [个人数, 小组数]。
     */
    @Transactional
    public int[] confirmItems(List<Rewriter.RewrittenItem> items, Long sessionId,
                               Long userId,
                               boolean toPersonal, boolean toOrg) {
        int personal = 0, org = 0;
        for (Rewriter.RewrittenItem item : items) {
            if (toPersonal) {
                router.routeToPersonal(item, sessionId, userId);
                personal++;
            }
            if (toOrg) {
                router.routeToOrg(item, sessionId, userId);
                org++;
            }
        }
        return new int[]{personal, org};
    }
}
