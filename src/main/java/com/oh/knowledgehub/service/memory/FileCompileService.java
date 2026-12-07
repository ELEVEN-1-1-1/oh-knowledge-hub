package com.oh.knowledgehub.service.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.oh.knowledgehub.entity.MemoryFact;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.AiSessionMapper;
import com.oh.knowledgehub.mapper.MemoryFactMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import com.oh.knowledgehub.entity.AiSession;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 记忆文件编译服务
 *
 * <p>按依赖链依次编译 today.md / week.md / longterm.md / facts.md，
 * 最后 assemble 成 memory.md。每个步骤独立 hash 校验，无变化跳过。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileCompileService {

    private final LlmClient claudeClient;
    private final MemoryFactMapper factMapper;
    private final AiSessionMapper sessionMapper;

    /** 记忆文件根目录 */
    private static final String MEMORY_ROOT = "data/memory";

    /** 最大字数限制 */
    private static final int MAX_TODAY_CHARS = 300;
    private static final int MAX_WEEK_CHARS = 600;
    private static final int MAX_LONGTERM_CHARS = 1000;
    private static final int MAX_FACTS_CHARS = 500;

    public void compileAll(Long userId) {
        String dir = memoryDir(userId);
        ensureDir(dir);

        // ① compileToday
        compileToday(dir, userId);

        // ② compileWeek
        compileWeek(dir, userId);

        // ③ compileLongterm
        compileLongterm(dir, userId);

        // ④ compileFacts
        compileFacts(dir, userId);

        // ⑤ assemble
        assemble(dir, userId);

        
        log.info("[Memory] Compiled all memory files for user={} ws={}", userId);
    }

    /**
     * 只编译 today 并 assemble（每 N 轮对话触发）
     * 不碰 week / longterm / facts
     */
    public void compileTodayOnly(Long userId) {
        String dir = memoryDir(userId);
        ensureDir(dir);
        compileToday(dir, userId);
        assemble(dir, userId);
    }


    /** compileToday: 今日所有 session 摘要 → today.md */
    private void compileToday(String dir, Long userId) {
        // 查今天有摘要的 session
        LocalDateTime todayStart = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);
        List<AiSession> sessions = sessionMapper.selectList(
                new LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getUserId, userId)
                        
                        .isNotNull(AiSession::getSummary)
                        .ne(AiSession::getSummary, "")
                        .ge(AiSession::getUpdatedAt, todayStart)
        );

        if (sessions.isEmpty()) {
            log.debug("[Memory] No session summaries today, skip compileToday");
            return;
        }

        // 把所有摘要拼起来
        String input = sessions.stream()
                .map(s -> "---\n" + s.getSummary())
                .collect(Collectors.joining("\n"));

        String output = safeCompile(input, dir, "today.md",
                "请将以下今日对话要点压缩为 300 字以内的摘要，保留核心主题和决策。",
                MAX_TODAY_CHARS);
        if (output != null) writeFile(dir, "today.md", output);
    }


    /** compileWeek: 最近 7 天所有 session 摘要 → week.md */
    private void compileWeek(String dir, Long userId) {
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);
        List<AiSession> recentSessions = sessionMapper.selectList(
                new LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getUserId, userId)
                        
                        .isNotNull(AiSession::getSummary)
                        .ne(AiSession::getSummary, "")
                        .ge(AiSession::getUpdatedAt, sevenDaysAgo)
                        .orderByDesc(AiSession::getUpdatedAt)
        );
        if (recentSessions.isEmpty()) return;

        String input = recentSessions.stream()
                .map(s -> "---\n" + s.getSummary())
                .collect(Collectors.joining("\n"));
        String output = safeCompile(input, dir, "week.md",
                "请将以下 7 天内的所有对话摘要压缩为 600 字以内的周报，提炼核心进展和重要决策。",
                MAX_WEEK_CHARS);
        if (output != null) writeFile(dir, "week.md", output);
    }

    /** compileLongterm: 历史 longterm.md + 本周 week.md → longterm.md */
    private void compileLongterm(String dir, Long userId) {
        String oldLongterm = readFile(dir, "longterm.md");
        String weekContent = readFile(dir, "week.md");

        boolean weekEmpty = isEmpty(weekContent);
        boolean longtermEmpty = isEmpty(oldLongterm);

        // 空输入硬拦截：不调 LLM，直接写占位符
        if (weekEmpty && longtermEmpty) {
            writeFile(dir, "longterm.md", "（暂无）");
            return;
        }

        String input = "历史长期关注：\n" + (longtermEmpty ? "（无）" : oldLongterm)
                + "\n\n本周重点：\n" + (weekEmpty ? "（无）" : weekContent);

        String output = safeCompile(input, dir, "longterm.md",
                "请结合历史长期关注和本周新进展，更新长期关注方向（1000 字以内）。"
                + "保持重要的历史信息，合并本周新增的长期趋势。",
                MAX_LONGTERM_CHARS);
        if (output != null) writeFile(dir, "longterm.md", output);
    }

    /** compileFacts: today.md + week.md + t_memory_fact → facts.md */
    private void compileFacts(String dir, Long userId) {
        String todayContent = readFile(dir, "today.md");
        String weekContent = readFile(dir, "week.md");

        List<MemoryFact> pinnedFacts = factMapper.findPinned(userId);
        String pinnedStr = pinnedFacts.stream()
                .map(f -> "- " + f.getFact())
                .collect(Collectors.joining("\n"));

        // 空输入硬拦截
        if (isEmpty(todayContent) && isEmpty(weekContent) && pinnedStr.isEmpty()) {
            writeFile(dir, "facts.md", "（暂无）");
            return;
        }

        String input = "今日动态：\n" + (todayContent.isEmpty() ? "（无）" : todayContent)
                + "\n\n本周重点：\n" + (weekContent.isEmpty() ? "（无）" : weekContent)
                + "\n\n置顶事实：\n" + (pinnedStr.isEmpty() ? "（无）" : pinnedStr);

        String output = safeCompile(input, dir, "facts.md",
                "请从以上信息中提炼最核心的 5-10 条事实，500 字以内。"
                + "置顶事实必须包含，其他事实按重要性排序。",
                MAX_FACTS_CHARS);
        if (output != null) writeFile(dir, "facts.md", output);
    }

    /** assemble: 四块拼接 → memory.md（纯拼接，不调 LLM） */
    private void assemble(String dir, Long userId) {
        String today = readFile(dir, "today.md");
        String week = readFile(dir, "week.md");
        String longterm = readFile(dir, "longterm.md");
        String facts = readFile(dir, "facts.md");

        String assembled = "# \uD83D\uDCCB 今日动态\n" + (today.isEmpty() ? "（暂无）" : today) + "\n\n"
                + "# \uD83D\uDCC6 本周重点\n" + (week.isEmpty() ? "（暂无）" : week) + "\n\n"
                + "# \uD83C\uDFAF 长期关注\n" + (longterm.isEmpty() ? "（暂无）" : longterm) + "\n\n"
                + "# \uD83D\uDCCC 事实\n" + (facts.isEmpty() ? "（暂无）" : facts);

        // hash 校验
        String lastContent = readFile(dir, "memory.md");
        String newHash = sha256(assembled);
        String oldHash = sha256(lastContent);

        if (newHash.equals(oldHash) && !lastContent.isEmpty()) {
            log.debug("[Memory] memory.md unchanged, skip write");
            return;
        }

        writeFile(dir, "memory.md", assembled);
        log.info("[Memory] memory.md assembled ({} chars)", assembled.length());
    }

    // ===== 工具方法 =====

    /** 内容为空或占位符 */
    private boolean isEmpty(String s) {
        return s == null || s.isBlank() || s.equals("（暂无）") || s.equals("(none)");
    }

    private String memoryDir(Long userId) {
        return MEMORY_ROOT + "/" + userId + "_1";
    }

    private void ensureDir(String dir) {
        try { Files.createDirectories(Paths.get(dir)); } catch (IOException e) {
            log.warn("[Memory] Failed to create dir: {}", e.getMessage());
        }
    }

    private void writeFile(String dir, String filename, String content) {
        try {
            Files.writeString(Paths.get(dir, filename), content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("[Memory] Failed to write {}: {}", filename, e.getMessage());
        }
    }

    private String readFile(String dir, String filename) {
        try {
            Path path = Paths.get(dir, filename);
            return Files.exists(path) ? Files.readString(path, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** 安全编译：对比「上次输入指纹」，输入无变化则跳过 LLM */
    private String safeCompile(String input, String dir, String filename,
                                String instruction, int maxChars) {
        String inputHash = sha256(input);
        // 上次编译时的输入指纹（存于 {filename}.hash）
        String lastInputHash = readFile(dir, filename + ".hash").trim();

        if (!lastInputHash.isEmpty() && inputHash.equals(lastInputHash)) {
            log.debug("[Memory] {} input unchanged, skip LLM", filename);
            return null;
        }

        try {
            String result = claudeClient.lightChatSync(instruction, input);
            if (result == null || result.isBlank()) return null;
            if (result.length() > maxChars) result = result.substring(0, maxChars);
            // 记录本次输入指纹，供下次对比
            writeFile(dir, filename + ".hash", inputHash);
            return result;
        } catch (Exception e) {
            log.warn("[Memory] LLM compile failed for {}: {}", filename, e.getMessage());
            return null;
        }
    }

    private String sha256(String s) {
        try {
            if (s == null || s.isEmpty()) return "";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
