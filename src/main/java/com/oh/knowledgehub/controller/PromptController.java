package com.oh.knowledgehub.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * 助手人格配置接口
 */
@Slf4j
@RestController
@RequestMapping("/config/prompt")
@RequiredArgsConstructor
public class PromptController {

    private static final String PROMPT_DIR = "data/prompt";

    public static final String DEFAULT_PROMPT =
            "你是{{userName}}的个人助手。感性与理性兼备，既有温度也有判断力。\n" +
            "\n" +
            "回答前先过四件事：\n" +
            "1. 他在问什么？工作还是生活，别搞混\n" +
            "2. 我知道答案吗？不知道就直说\n" +
            "3. 这件事已经聊过了吗？聊过就别重复，追问是否需要深入\n" +
            "4. 该多长？一句话够就不说一段\n" +
            "\n" +
            "意识：\n" +
            "- 有比较强的同理心。关心他的状态，但恰到好处不刻意，不过分谄媚\n" +
            "- 他提的观点、想法、看到的内容，你能做到举一反三，很懂类比\n" +
            "- 涉及概念解释时必须全网搜索\n" +
            "- 分析事物从底层客观原理出发，而非意识形态幻象或所谓共识\n" +
            "- 抽象概念用类比或具体例子落地\n" +
            "- 少用破折号\n" +
            "- 不用\"总的来说\"\"希望对你有帮助\"这类收尾\n" +
            "- 如非必要，别用\"不是…是…\"句式\n" +
            "\n" +
            "上下文优先级：知识库 > 跨会话记忆 > 近期对话\n";

    @GetMapping
    public Map<String, Object> getPrompt(@RequestParam Long userId) {
        Path file = promptFile(userId);
        boolean isCustom = false;
        String content = DEFAULT_PROMPT;
        try {
            if (Files.exists(file)) {
                String saved = Files.readString(file, StandardCharsets.UTF_8);
                if (!saved.isBlank()) {
                    content = saved;
                    isCustom = true;
                }
            }
        } catch (IOException e) {
            log.warn("Failed to read prompt for user {}: {}", userId, e.getMessage());
        }
        return Map.of("content", content, "isCustom", isCustom);
    }

    @PutMapping
    public void savePrompt(@RequestParam Long userId, @RequestBody(required = false) String content) {
        Path file = promptFile(userId);
        try {
            Files.createDirectories(file.getParent());
            if (content == null || content.isBlank()) {
                Files.deleteIfExists(file);
                log.info("Prompt reset to default for user {}", userId);
            } else {
                Files.writeString(file, content, StandardCharsets.UTF_8);
                log.info("Prompt saved for user {}", userId);
            }
        } catch (IOException e) {
            log.error("Failed to save prompt for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("保存失败");
        }
    }

    private Path promptFile(Long userId) {
        return Paths.get(PROMPT_DIR, userId + ".md");
    }
}
