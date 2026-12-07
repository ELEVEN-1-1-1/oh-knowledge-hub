package com.oh.knowledgehub.service.curation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.llm.PromptTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识提取器 — 用 Sonnet 从对话切片中提取可沉淀的知识条目
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Extractor {

    private final LlmClient claudeClient;
    private final PromptTemplates promptTemplates;
    private final ObjectMapper objectMapper;

    public record ExtractedItem(
            String title,
            String content,
            List<String> tags,
            String summary
    ) {}

    /**
     * 从切片中批量提取知识条目
     */
    public List<ExtractedItem> extract(List<Slicer.Slice> slices) {
        if (slices.isEmpty()) return List.of();
        log.info("Extractor starting: {} slices", slices.size());

        // 合并所有切片为一个对话文本
        StringBuilder dialogText = new StringBuilder();
        for (Slicer.Slice slice : slices) {
            dialogText.append("--- ").append(slice.summary()).append(" ---\n");
            for (var msg : slice.messages()) {
                dialogText.append(msg.getRole()).append(": ").append(msg.getContent()).append("\n\n");
            }
        }

        String systemPrompt = promptTemplates.get("curation_extract");

        try {
            String json = claudeClient.chatSync(systemPrompt, dialogText.toString(), true);
            Map<String, Object> result = objectMapper.readValue(json,
                    new TypeReference<Map<String, Object>>() {});

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) result.get("items");
            if (items == null) return List.of();

            return items.stream().map(item -> {
                String title = (String) item.getOrDefault("title", "Untitled");
                String content = (String) item.getOrDefault("content", "");
                @SuppressWarnings("unchecked")
                List<String> tags = (List<String>) item.getOrDefault("tags", List.of());
                String summary = (String) item.getOrDefault("summary", "");
                return new ExtractedItem(title, content, tags, summary);
            }).toList();

        } catch (Exception e) {
            log.error("Extraction failed: {}", e.getMessage(), e);
            return List.of();
        }
    }
}
