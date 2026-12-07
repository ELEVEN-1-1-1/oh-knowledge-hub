package com.oh.knowledgehub.llm;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prompt 模板管理 — 从 prompts/ 目录加载 .md 文件，支持变量替换
 *
 * <p>文件映射：
 * <ul>
 *   <li>curation_extract.md — 知识提取</li>
 *   <li>curation_rewrite.md — 改写润色</li>
 * </ul>
 */
@Slf4j
@Component
public class PromptTemplates {

    private final Map<String, String> templates = new ConcurrentHashMap<>();

    // 内置模板
    private static final String[] BUILTIN_TEMPLATES = {
            "curation_extract",
            "curation_rewrite"
    };

    @PostConstruct
    void init() {
        for (String name : BUILTIN_TEMPLATES) {
            try {
                ClassPathResource resource = new ClassPathResource("prompts/" + name + ".md");
                String content = resource.getContentAsString(StandardCharsets.UTF_8);
                templates.put(name, content);
                log.info("Loaded prompt template: {}", name);
            } catch (IOException e) {
                log.warn("Prompt template '{}' not found, will use fallback", name);
            }
        }
    }

    /**
     * 获取模板，支持 {{key}} 变量替换
     */
    public String get(String name, Map<String, String> vars) {
        String template = templates.get(name);
        if (template == null) {
            return getFallback(name);
        }
        if (vars != null && !vars.isEmpty()) {
            for (Map.Entry<String, String> e : vars.entrySet()) {
                template = template.replace("{{" + e.getKey() + "}}", e.getValue());
            }
        }
        return template;
    }

    public String get(String name) {
        return get(name, null);
    }

    // ===================== 内置 fallback =====================

    private String getFallback(String name) {
        return switch (name) {
            case "curation_extract" -> """
                你是一个伴生式知识中枢的内容提取器。从对话历史中提取所有值得沉淀为知识的内容。
                
                提取范围不限于技术——设计理念、哲学观点、生活经验、健康知识、方法论、跨领域类比
                都应被识别。核心标准是内容的实质深度和可复用性，不是话题类型。
                
                对每条提取内容输出 JSON：
                {
                  "items": [
                    {
                      "title": "笔记标题",
                      "content": "markdown 格式正文",
                      "tags": ["tag1", "tag2"],
                      "summary": "一句话摘要"
                    }
                  ]
                }
                
                只输出 JSON，不要其他文字。
                """;

            case "curation_rewrite" -> """
                你是一个伴生式知识中枢的内容改写器。把原始对话整理为结构化的 Markdown 文档。
                
                适用范围：技术文档、设计理念、哲学观点、生活经验、方法论总结等，不做领域限制。
                
                要求：
                1. 去除口语化表达、语气词
                2. 补充上下文以确保独立可读
                3. 技术内容添加代码高亮（```java 等）
                4. 非技术内容使用恰当的标题层级和段落结构
                5. 保留关键细节和核心观点
                
                输出改写后的 Markdown。
                """;

            default -> "You are a helpful AI assistant.";
        };
    }
}
