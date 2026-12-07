package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.service.curation.CurationPipeline;
import com.oh.knowledgehub.service.curation.Rewriter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.context.SecurityContextHolder;

@Slf4j
@RestController
@RequestMapping("/kb")
@RequiredArgsConstructor
@Tag(name = "整编", description = "知识提取与入库")
public class CurationController {

    private final CurationPipeline curationPipeline;

    @Operation(summary = "消息级提取 — 直接入个人库")
    @PostMapping("/curate/message/{messageId}")
    public Result<?> curateMessageEndpoint(@PathVariable Long messageId) {
        Long userId = getCurrentUserId();

        int[] counts = curationPipeline.runForMessage(messageId, userId);
        if (counts[0] == 0) {
            return Result.ok(Map.of("candidates", 0, "messageId", messageId,
                    "warning", "该消息未提取到可沉淀的知识点"));
        }
        return Result.ok(Map.of(
                "candidates", counts[0],
                "personal", counts[0],
                "messageId", messageId));
    }

    @Operation(summary = "会话级提取 — 返回事实清单，由用户确认去向")
    @PostMapping("/curate/session/{sessionId}")
    public Result<?> extractSession(@PathVariable Long sessionId) {
        Long userId = getCurrentUserId();

        List<Rewriter.RewrittenItem> items = curationPipeline.extractSession(sessionId, userId);
        if (items.isEmpty()) {
            return Result.ok(Map.of("candidates", 0, "sessionId", sessionId,
                    "warning", "该对话未提取到可沉淀的知识点"));
        }

        return Result.ok(Map.of(
                "candidates", items.size(),
                "items", items.stream().map(item -> Map.of(
                        "title", item.title(),
                        "content", item.content(),
                        "summary", item.summary() != null ? item.summary() : item.title(),
                        "tags", item.tags()
                )).toList(),
                "sessionId", sessionId));
    }

    @Operation(summary = "确认入库 — 将用户勾选的条目写入指定库")
    @PostMapping("/curate/confirm")
    public Result<?> confirmExtraction(@RequestBody Map<String, Object> body) {
        Long userId = getCurrentUserId();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsData = (List<Map<String, Object>>) body.get("items");
        boolean toPersonal = Boolean.TRUE.equals(body.get("toPersonal"));
        boolean toOrg = Boolean.TRUE.equals(body.get("toOrg"));
        Long sessionId = body.get("sessionId") instanceof Number
                ? ((Number) body.get("sessionId")).longValue() : null;

        if (itemsData == null || itemsData.isEmpty()) {
            return Result.badRequest("items 不能为空");
        }

        List<Rewriter.RewrittenItem> items = itemsData.stream().map(d -> {
            @SuppressWarnings("unchecked")
            List<String> tags = (List<String>) d.getOrDefault("tags", List.of());
            return new Rewriter.RewrittenItem(
                    (String) d.get("title"),
                    (String) d.get("content"),
                    (String) d.get("content"),
                    tags,
                    (String) d.get("summary")
            );
        }).toList();

        int[] counts = curationPipeline.confirmItems(items, sessionId, userId, toPersonal, toOrg);

        return Result.ok(Map.of(
                "personal", counts[0],
                "org", counts[1],
                "total", counts[0] + counts[1]));
    }

    private Long getCurrentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof Long ? (Long) principal : 1L;
    }
}
