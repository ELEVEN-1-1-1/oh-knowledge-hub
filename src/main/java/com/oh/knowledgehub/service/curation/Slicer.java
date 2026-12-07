package com.oh.knowledgehub.service.curation;

import com.oh.knowledgehub.entity.AiMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 切片器 — 按 USER-ASSISTANT 配对或主题边界切分对话
 */
@Slf4j
@Component
public class Slicer {

    /**
     * 对话切片
     */
    public record Slice(
            int index,
            List<AiMessage> messages,
            String summary  // 切片摘要
    ) {}

    /**
     * 按 USER-ASSISTANT 配对切片，相邻的 USER+ASSISTANT 合并为一个 Slice
     */
    public List<Slice> slice(List<AiMessage> messages) {
        List<Slice> slices = new ArrayList<>();
        List<AiMessage> buffer = new ArrayList<>();
        int sliceIdx = 0;

        for (AiMessage msg : messages) {
            buffer.add(msg);
            // ASSISTANT 消息视为切片边界
            if ("ASSISTANT".equals(msg.getRole()) && !buffer.isEmpty()) {
                String summary = buildSummary(buffer);
                slices.add(new Slice(sliceIdx++, new ArrayList<>(buffer), summary));
                buffer.clear();
            }
        }

        // 剩余消息（应该都是 USER 消息无回复的情况）
        if (!buffer.isEmpty()) {
            slices.add(new Slice(sliceIdx, new ArrayList<>(buffer), "未完成的对话"));
        }

        return slices;
    }

    private String buildSummary(List<AiMessage> msgs) {
        for (AiMessage m : msgs) {
            if ("USER".equals(m.getRole())) {
                String s = m.getContent();
                return s.length() > 80 ? s.substring(0, 80) + "..." : s;
            }
        }
        return "对话切片";
    }
}
