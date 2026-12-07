package com.oh.knowledgehub.service.curation;

import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.llm.PromptTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 改写器 — 将原始对话改写为结构化 Markdown 文档
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Rewriter {

    private final LlmClient claudeClient;
    private final PromptTemplates promptTemplates;

    public record RewrittenItem(
            String title,
            String content,
            String originalContent,
            List<String> tags,
            String summary
    ) {}

    public List<RewrittenItem> rewrite(List<Extractor.ExtractedItem> items) {
        List<RewrittenItem> results = new ArrayList<>();
        String rewritePrompt = promptTemplates.get("curation_rewrite");

        for (Extractor.ExtractedItem item : items) {
            try {
                String userMsg = String.format(
                        "标题: %s\n原始对话内容:\n%s\n\n请改写为结构化 Markdown。",
                        item.title(), item.content());
                String rewritten = claudeClient.lightChatSync(rewritePrompt, userMsg);

                results.add(new RewrittenItem(
                        item.title(), rewritten, item.content(),
                        item.tags(), item.summary()
                ));
            } catch (Exception e) {
                log.warn("Rewrite failed for '{}': {}", item.title(), e.getMessage());
                results.add(new RewrittenItem(
                        item.title(), item.content(), item.content(),
                        item.tags(), item.summary()));
            }
        }

        return results;
    }
}
