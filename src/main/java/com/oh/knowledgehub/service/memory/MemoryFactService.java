package com.oh.knowledgehub.service.memory;

import com.oh.knowledgehub.entity.MemoryFact;
import com.oh.knowledgehub.mapper.MemoryFactMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 事实检索服务
 *
 * <p>在 ChatOrchestrator 中调用，按标签/关键词检索事实，
 * 置顶事实始终返回，作为 memory.md 的补充。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemoryFactService {

    private final MemoryFactMapper factMapper;

    private static final Set<String> TECH_TAGS = Set.of(
        "spring", "java", "vue", "react", "mysql", "docker",
        "redis", "mq", "kafka", "ai", "llm", "python",
        "javascript", "typescript", "go", "rust", "kubernetes",
        "微服务", "架构", "数据库", "前端", "后端", "部署"
    );

    /**
     * 搜索相关事实
     * 策略：置顶始终返回 → 标签匹配 → 关键词补充（不足3条时触发）→ 合并去重 → 返回≤5条
     */
    public List<MemoryFact> search(String query, Long userId) {
        // 1. 置顶事实始终返回
        List<MemoryFact> pinned = factMapper.findPinned(userId);

        // 2. 标签匹配
        List<String> tags = extractTags(query);
        List<MemoryFact> tagged = tags.isEmpty()
                ? List.of()
                : factMapper.findByAnyTag(userId, tags);

        // 3. 关键词补充（不足3条时）
        if (tagged.size() < 3) {
            List<MemoryFact> kw = factMapper.searchByKeyword(userId, query);
            // 合并
            Set<Long> seen = new HashSet<>();
            tagged.forEach(f -> seen.add(f.getId()));
            for (MemoryFact f : kw) {
                if (seen.add(f.getId())) {
                    tagged.add(f);
                }
            }
        }

        // 4. 合并去重
        Set<Long> seen = pinned.stream().map(MemoryFact::getId).collect(Collectors.toSet());
        List<MemoryFact> results = new ArrayList<>(pinned);
        for (MemoryFact f : tagged) {
            if (seen.add(f.getId())) results.add(f);
        }

        // 返回最多5条
        return results.size() > 5 ? results.subList(0, 5) : results;
    }

    /** 从用户消息中提取技术标签 */
    private List<String> extractTags(String query) {
        if (query == null || query.isBlank()) return List.of();
        String lower = query.toLowerCase();
        return TECH_TAGS.stream()
                .filter(tag -> lower.contains(tag.toLowerCase()))
                .collect(Collectors.toList());
    }
}