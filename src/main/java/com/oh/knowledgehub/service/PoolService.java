package com.oh.knowledgehub.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class PoolService {

    private final KbProperties kbProperties;
    private final LlmClient llmClient;
    private final KbPersonalDocMapper docMapper;
    private final ObjectMapper objectMapper;

    private Path poolDir() {
        return Paths.get(kbProperties.getPool().getPath());
    }

    // ==================== 文件操作 ====================

    /** 列出自由区所有 .md 文件 */
    public List<PoolFile> listFiles() {
        Path dir = poolDir();
        if (!Files.exists(dir)) return List.of();
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(p -> p.toString().endsWith(".md"))
                    .filter(Files::isRegularFile)
                    .map(this::toPoolFile)
                    .sorted(Comparator.comparing(PoolFile::lastModified).reversed())
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("list pool files failed", e);
            return List.of();
        }
    }

    /** 读取单个文件 */
    public String readFile(String relativePath) {
        Path file = poolDir().resolve(relativePath);
        if (!Files.exists(file)) return null;
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("read pool file failed: {}", relativePath, e);
            return null;
        }
    }

    /** 保存文件（创建或覆盖） */
    public void saveFile(String relativePath, String content) {
        Path file = poolDir().resolve(relativePath);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("save pool file failed: {}", relativePath, e);
            throw new RuntimeException("保存自由区文件失败", e);
        }
    }

    /** 按文件名和内容搜索 */
    public List<PoolFile> search(String keyword) {
        Path dir = poolDir();
        if (!Files.exists(dir)) return List.of();
        String lower = keyword.toLowerCase();
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(p -> p.toString().endsWith(".md"))
                    .filter(p -> {
                        if (p.getFileName().toString().toLowerCase().contains(lower)) return true;
                        try {
                            return Files.readString(p).toLowerCase().contains(lower);
                        } catch (IOException e) { return false; }
                    })
                    .map(this::toPoolFile)
                    .sorted(Comparator.comparing(PoolFile::lastModified).reversed())
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("search pool files failed", e);
            return List.of();
        }
    }

    // ==================== 导入成品库 ====================

    /** 单文件导入 */
    public KbPersonalDoc importToKb(String relativePath, String category, String title) {
        String content = readFile(relativePath);
        if (content == null) throw new RuntimeException("文件不存在: " + relativePath);

        // AI 生成标签
        List<String> aiTags = generateTags(content);

        KbPersonalDoc doc = new KbPersonalDoc();
        doc.setUserId(1L);
        doc.setTitle(title != null ? title : stripExtension(relativePath));
        doc.setContentMd(content);
        doc.setCategory(category != null ? category : "Crucible/原矿");
        doc.setTags(String.join(",", aiTags));
        doc.setStatus("PUBLISHED");
        doc.setSourceSessionId(null);
        doc.setSourceMessageId(null);
        docMapper.insert(doc);
        log.info("pool file imported: {} -> doc#{} tags={}", relativePath, doc.getId(), aiTags);
        return doc;
    }

    // ==================== 内部方法 ====================

    private PoolFile toPoolFile(Path p) {
        try {
            long size = Files.size(p);
            long lastModified = Files.getLastModifiedTime(p).toInstant().toEpochMilli();
            return new PoolFile(p.getFileName().toString(), size, lastModified);
        } catch (IOException e) {
            return new PoolFile(p.getFileName().toString(), 0, 0);
        }
    }

    /** AI 标签生成 */
    private List<String> generateTags(String content) {
        String systemPrompt = """
                你是一个知识分类助手。根据用户提供的内容，提取 2-5 个标签。
                标签应该是简短的、描述性的关键词，用逗号分隔。
                只输出标签列表，不要输出任何其他内容。
                例如：Spring,配置,依赖注入,AOP""";

        try {
            String result = llmClient.lightChatSync(systemPrompt, content);
            if (result == null || result.isBlank()) return List.of("ai-generated");
            return Arrays.stream(result.split("[,，]"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("AI tag generation failed, using default", e);
            return List.of("ai-generated");
        }
    }

    private String stripExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        return lastDot > 0 ? filename.substring(0, lastDot) : filename;
    }

    // ==================== 数据类 ====================

    public record PoolFile(String name, long size, long lastModified) {}
}
