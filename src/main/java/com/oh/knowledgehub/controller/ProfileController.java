package com.oh.knowledgehub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.mapper.MemoryFactMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户档案配置接口
 */
@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/config/profile")
public class ProfileController {

    private static final String PROFILE_DIR = "data/profile";
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private final MemoryFactMapper factMapper;
    @GetMapping
    public ProfileData getProfile(@RequestParam Long userId) {
        Path file = profileFile(userId);
        try {
            if (Files.exists(file)) {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                return objectMapper.readValue(json, ProfileData.class);
            }
        } catch (IOException e) {
            log.warn("Failed to read profile for user {}: {}", userId, e.getMessage());
        }
        return new ProfileData();
    }

    @PutMapping
    public void saveProfile(@RequestParam Long userId, @RequestBody ProfileData data) {
        Path file = profileFile(userId);
        try {
            Files.createDirectories(file.getParent());
            objectMapper.writeValue(file.toFile(), data);
            log.info("Profile saved for user {}", userId);
        } catch (IOException e) {
            log.error("Failed to save profile for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("保存失败");
        }
    }

    public static ProfileData loadProfile(Long userId) {
        Path file = Paths.get(PROFILE_DIR, userId + ".json");
        try {
            if (Files.exists(file)) {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                return objectMapper.readValue(json, ProfileData.class);
            }
        } catch (IOException e) {
            // silent
        }
        return new ProfileData();
    }

    @GetMapping("/memory")
    public Map<String, Object> getMemory(@RequestParam Long userId,
                                          @RequestParam(defaultValue = "1") Long workspaceId) {
        Path memoryFile = Paths.get("data/memory", userId + "_" + workspaceId, "memory.md");
        log.info("Reading memory from: {}", memoryFile.toAbsolutePath());
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, String>> sections = new ArrayList<>();

        try {
            if (!Files.exists(memoryFile)) {
                log.info("Memory file not found at {}", memoryFile.toAbsolutePath());
                result.put("sections", sections);
                return result;
            }

            String content = Files.readString(memoryFile, StandardCharsets.UTF_8);
            // memory.md 格式: # 📋 今日动态\n...\n# 📆 本周重点\n...
            String[] parts = content.split("\n# ");
            for (String part : parts) {
                if (part.isBlank()) continue;
                String effective = part;
                // 第一个 part 可能以 "# " 开头
                if (!effective.startsWith("# ")) effective = "# " + effective;
                int newline = effective.indexOf('\n');
                if (newline < 0) continue;
                String title = effective.substring(0, newline).trim();
                title = title.replaceFirst("^# *", ""); // 去掉 # 前缀
                String body = effective.substring(newline + 1).trim();
                if (body.isEmpty() || body.equals("（暂无）") || body.equals("(none)")) continue;
                if (body.length() > 200) body = body.substring(0, 200) + "...";
                Map<String, String> section = new LinkedHashMap<>();
                section.put("title", title);
                section.put("body", body);
                sections.add(section);
            }
            result.put("compiledAt", java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")));
        } catch (IOException e) {
            log.warn("Failed to read memory for user {}: {}", userId, e.getMessage());
        }

        result.put("sections", sections);
        return result;
    }

    // ===== 置顶事实 CRUD =====

    @GetMapping("/memory-facts")
    public com.oh.knowledgehub.common.Result<java.util.List<com.oh.knowledgehub.entity.MemoryFact>> getPinnedFacts(@RequestParam Long userId) {
        return com.oh.knowledgehub.common.Result.ok(factMapper.findPinned(userId));
    }

    @PostMapping("/memory-facts")
    public void addFact(@RequestParam Long userId, @RequestBody Map<String, Object> body) {
        com.oh.knowledgehub.entity.MemoryFact fact = new com.oh.knowledgehub.entity.MemoryFact();
        fact.setUserId(userId);
        fact.setFact((String) body.get("fact"));
        fact.setPinned(1);
        factMapper.insert(fact);
    }

    @DeleteMapping("/memory-facts/{id}")
    public void deleteFact(@PathVariable Long id) {
        factMapper.deleteById(id);
    }

    @DeleteMapping("/memory")
    public void clearMemory(@RequestParam Long userId,
                             @RequestParam(defaultValue = "1") Long workspaceId) {
        Path dir = Paths.get("data/memory", userId + "_" + workspaceId);
        for (String file : new String[]{"today.md", "week.md", "longterm.md", "facts.md", "memory.md"}) {
            try {
                Files.writeString(dir.resolve(file), "（暂无）", StandardCharsets.UTF_8);
            } catch (IOException e) {
                log.warn("Failed to clear {}: {}", file, e.getMessage());
            }
        }
        log.info("Memory cleared for user {} ws {}", userId);
    }

    private Path profileFile(Long userId) {
        return Paths.get(PROFILE_DIR, userId + ".json");
    }

    public static class ProfileData {
        public String name;
        public String profile;

        public ProfileData() {}

        public ProfileData(String name, String profile) {
            this.name = name;
            this.profile = profile;
        }
    }
}
