package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.workspace.KbRetrievalGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Robot;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 工具路由器 — 按工具名路由到对应的 Service 方法。
 *
 * <p>每个工具体返回 JSON 字符串，成功和失败都有固定格式。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ToolRouter {

    private final HealthDailyMapper healthDailyMapper;
    private final KbPersonalDocMapper docMapper;
    private final KbRetrievalGateway kbGateway;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Long DEFAULT_USER_ID = 1L;

    public String execute(String toolName, String argumentsJson, Long userId) {
        try {
            JsonNode args = argumentsJson != null && !argumentsJson.isBlank()
                    ? objectMapper.readTree(argumentsJson) : objectMapper.createObjectNode();

            return switch (toolName) {
                case "get_today_health"    -> getTodayHealth(userId, args);
                case "get_weekly_health"   -> getWeeklyHealth(userId, args);
                case "get_health_card"     -> getHealthCard(userId, args);
                case "get_plan_card"       -> getPlanCard(userId, args);
                case "search_knowledge"    -> searchKnowledge(userId, args);
                case "run_command"         -> runCommand(args);
                case "open_app"            -> openApp(args);
                case "read_file"           -> readFile(args);
                case "take_screenshot"     -> takeScreenshot();
                default                    -> "{\"error\":\"未知工具: " + toolName + "\"}";
            };
        } catch (Exception e) {
            log.warn("[ToolRouter] 工具执行失败: {}", e.getMessage());
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }
    }

    private String getTodayHealth(Long userId, JsonNode args) {
        String dateStr = args.has("date") ? args.get("date").asText() : LocalDate.now().toString();
        LocalDate date = LocalDate.parse(dateStr);
        HealthDaily hd = healthDailyMapper.findByDate(userId, date);

        if (hd == null) return "{\"found\":false,\"date\":\"" + date + "\"}";

        Double baselineHr = healthDailyMapper.calcBaselineRestingHr(userId);
        Double baselineSleep = healthDailyMapper.calcBaselineSleepScore(userId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date.toString());
        result.put("restingHr", hd.getRestingHr());
        result.put("sleepScore", hd.getSleepScore() != null ? Math.round(hd.getSleepScore()) : null);
        result.put("sleepHours", hd.getSleepSecs() != null ? String.format("%.1f", hd.getSleepSecs() / 3600.0) : null);
        result.put("sleepQuality", hd.getSleepQuality());
        result.put("steps", hd.getSteps());
        result.put("pressure", hd.getPressure());
        result.put("emotion", hd.getEmotion());
        result.put("baselineHr", baselineHr != null ? Math.round(baselineHr) : null);
        result.put("baselineSleep", baselineSleep != null ? Math.round(baselineSleep) : null);
        return toJson(result);
    }

    private String getWeeklyHealth(Long userId, JsonNode args) {
        String from = args.has("from") ? args.get("from").asText() : LocalDate.now().minusDays(7).toString();
        String to = args.has("to") ? args.get("to").asText() : LocalDate.now().toString();

        List<HealthDaily> list = healthDailyMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<HealthDaily>()
                        .eq(HealthDaily::getUserId, userId)
                        .between(HealthDaily::getDate, LocalDate.parse(from), LocalDate.parse(to))
                        .orderByAsc(HealthDaily::getDate));

        List<Map<String, Object>> records = new ArrayList<>();
        for (HealthDaily hd : list) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("date", hd.getDate().toString());
            r.put("restingHr", hd.getRestingHr());
            r.put("sleepScore", hd.getSleepScore() != null ? Math.round(hd.getSleepScore()) : null);
            r.put("steps", hd.getSteps());
            records.add(r);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);
        result.put("days", records.size());
        result.put("records", records);
        return toJson(result);
    }

    private String getHealthCard(Long userId, JsonNode args) {
        String dateStr = args.has("date") ? args.get("date").asText() : LocalDate.now().toString();
        String title = "健康日报 " + dateStr;
        var doc = docMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.oh.knowledgehub.entity.KbPersonalDoc>()
                        .eq(com.oh.knowledgehub.entity.KbPersonalDoc::getUserId, userId)
                        .eq(com.oh.knowledgehub.entity.KbPersonalDoc::getTitle, title));

        if (doc == null) return "{\"found\":false,\"date\":\"" + dateStr + "\"}";

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("found", true);
        result.put("date", dateStr);
        result.put("content", doc.getContentMd());
        return toJson(result);
    }

    private String getPlanCard(Long userId, JsonNode args) {
        String dateStr = args.has("date") ? args.get("date").asText() : LocalDate.now().toString();
        String title = "行程方案 " + dateStr;
        var doc = docMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.oh.knowledgehub.entity.KbPersonalDoc>()
                        .eq(com.oh.knowledgehub.entity.KbPersonalDoc::getUserId, userId)
                        .eq(com.oh.knowledgehub.entity.KbPersonalDoc::getTitle, title));

        if (doc == null) return "{\"found\":false,\"date\":\"" + dateStr + "\"}";

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("found", true);
        result.put("date", dateStr);
        result.put("content", doc.getContentMd());
        return toJson(result);
    }

    private String searchKnowledge(Long userId, JsonNode args) {
        if (!args.has("query")) return "{\"error\":\"缺少 query 参数\"}";
        String query = args.get("query").asText();
        var docs = kbGateway.searchPersonalDocs(userId, query);
        if (docs == null || docs.isEmpty()) return "{\"results\":[]}";

        List<Map<String, Object>> items = new ArrayList<>();
        for (var doc : docs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("title", doc.getTitle());
            item.put("summary", doc.getSummary());
            item.put("category", doc.getCategory());
            item.put("content", doc.getContentMd());
            items.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("results", items);
        return toJson(result);
    }

    private static final Path WORK_DIR = Path.of(
            System.getProperty("user.home") + "/Desktop/伴生式知识中枢工作区");

    private static final Set<String> ALLOWED_APPS = Set.of(
            "calc", "notepad", "chrome", "firefox", "explorer", "code", "terminal");

    private static final Set<String> BLOCKED_CMDS = Set.of(
            "shutdown", "format", "del /f", "rmdir /s", "del /s /q",
            "reg delete", "reg add", "diskpart", "taskkill /f",
            "net user", "net share", "powershell");

    private String runCommand(JsonNode args) {
        String cmd = args.path("command").asText();
        if (cmd.isBlank()) return errorJson("命令为空");
        String lower = cmd.toLowerCase();
        for (String blocked : BLOCKED_CMDS) {
            if (lower.contains(blocked)) return errorJson("该命令已被安全策略禁止");
        }
        Process p = null;
        try {
            p = new ProcessBuilder("cmd", "/c", cmd)
                    .redirectErrorStream(true).start();
            final Process proc = p;
            final StringBuilder out = new StringBuilder();
            // 输出读取放到独立线程，避免 readLine 阻塞导致主线程 waitFor 超时失效
            Thread reader = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(proc.getInputStream(), Charset.forName("GBK")))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        synchronized (out) { out.append(line).append("\n"); }
                    }
                } catch (Exception ignored) {}
            });
            reader.setDaemon(true);
            reader.start();

            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return errorJson("命令执行超时（>30 秒），已终止");
            }
            reader.join(2000);
            return okJson("output", out.toString());
        } catch (Exception e) {
            if (p != null) p.destroyForcibly();
            return errorJson("命令执行失败: " + e.getMessage());
        }
    }

    private String openApp(JsonNode args) {
        String app = args.path("app").asText().toLowerCase();
        if (!ALLOWED_APPS.contains(app)) return errorJson("应用不在白名单中: " + app);
        try {
            // start 是 cmd 内置命令，需经 cmd /c 调用；"" 为空标题占位
            new ProcessBuilder("cmd", "/c", "start", "", app).start();
            return okJson("opened", app);
        } catch (IOException e) {
            return errorJson("无法打开应用: " + e.getMessage());
        }
    }

    private String readFile(JsonNode args) {
        if (!Files.exists(WORK_DIR)) return errorJson("工作区目录不存在");
        String fileName = args.path("path").asText();
        Path p = WORK_DIR.resolve(fileName).normalize();
        if (!p.startsWith(WORK_DIR)) return errorJson("文件路径超出工作区范围");
        if (!Files.exists(p)) return errorJson("文件不存在: " + fileName);
        try {
            String content = Files.readString(p, StandardCharsets.UTF_8);
            if (content.length() > 5000) {
                content = content.substring(0, 2000) + "\n...(中段已截断)\n"
                        + content.substring(content.length() - 2000);
            }
            return okJson("content", content);
        } catch (IOException e) {
            return errorJson("读取文件失败: " + e.getMessage());
        }
    }

    private String takeScreenshot() {
        try {
            Robot robot = new Robot();
            Rectangle screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
            BufferedImage img = robot.createScreenCapture(screen);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            String base64 = Base64.getEncoder().encodeToString(out.toByteArray());
            return okJson("image_base64", base64);
        } catch (Exception e) {
            return errorJson("截屏失败: " + e.getMessage());
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String okJson(String key, Object value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(key, value);
        return toJson(m);
    }

    private String errorJson(String message) {
        return "{\"error\":\"" + message.replace("\"", "'") + "\"}";
    }
}
