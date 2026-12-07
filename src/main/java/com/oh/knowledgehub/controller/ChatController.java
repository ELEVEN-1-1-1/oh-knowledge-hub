package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.AiSession;
import com.oh.knowledgehub.service.ChatOrchestrator;
import com.oh.knowledgehub.signal.MemoryTrigger;
import com.oh.knowledgehub.service.ConversationStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * AI 对话控制器 — SSE 流式 + 项目伴生
 */
@Slf4j
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
@Tag(name = "AI 对话", description = "SSE 流式对话、会话管理")
public class ChatController {

    private final ConversationStore conversationStore;
    private final ChatOrchestrator chatOrchestrator;
    private final MemoryTrigger memoryTrigger;

    @Operation(summary = "创建新会话")
    @PostMapping("/sessions")
    public Result<AiSession> createSession(@RequestBody Map<String, Object> body) {
        Long userId = getCurrentUserId();
        String mode = (String) body.getOrDefault("mode", "GENERAL");
        Long projectId = body.containsKey("projectId")
                ? ((Number) body.get("projectId")).longValue() : null;

        AiSession session = conversationStore.createSession(userId, mode, projectId);
        log.info("[PIPELINE] 创建会话 sessionId={}, mode={}", session.getId(), mode);
        return Result.ok(session);
    }

    @Operation(summary = "流式对话 — SSE")
    @PostMapping(value = "/sessions/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMessage(@PathVariable Long id,
                                     @RequestBody Map<String, String> body) {
        Long userId = getCurrentUserId();
        String content = body.get("content");
        String imageUrls = body.get("imageUrls");

        log.info("[PIPELINE] >>> 收到用户消息 sessionId={}, content=\"{}\"", id,
                content.length() > 50 ? content.substring(0, 50) + "..." : content);
        return chatOrchestrator.streamChat(id, userId, content, imageUrls);
    }

    @Operation(summary = "获取会话历史消息")
    @GetMapping("/sessions/{id}/messages")
    public Result<?> getMessages(@PathVariable Long id) {
        return Result.ok(conversationStore.getSessionMessages(id));
    }

    @Operation(summary = "列出所有会话")
    @GetMapping("/sessions")
    public Result<?> listSessions() {
        Long userId = getCurrentUserId();
        return Result.ok(conversationStore.listSessions(userId));
    }

    @Operation(summary = "删除最后一轮对话（修改/中断时清理数据库）")
    @DeleteMapping("/sessions/{id}/messages/last-round")
    public Result<?> deleteLastRound(@PathVariable Long id) {
        log.info("[PIPELINE] 删除最后一轮 sessionId={}", id);
        conversationStore.deleteLastRound(id);
        return Result.ok();
    }

    @Operation(summary = "删除整个会话（测试回滚用）")
    @DeleteMapping("/sessions/{id}")
    public Result<?> deleteSession(@PathVariable Long id) {
        log.info("[PIPELINE] 删除整个会话 sessionId={}", id);
        Long userId = getCurrentUserId();
        memoryTrigger.notifySessionEnd(id, userId);
        conversationStore.deleteSession(id);
        return Result.ok();
    }

    @Operation(summary = "置顶/取消置顶会话")
    @PutMapping("/sessions/{id}/pin")
    public Result<?> pinSession(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        boolean pinned = body.getOrDefault("pinned", true);
        conversationStore.updatePinned(id, pinned);
        return Result.ok(Map.of("pinned", pinned));
    }

    @Operation(summary = "更新会话标题")
    @PutMapping("/sessions/{id}/title")
    public Result<?> updateSessionTitle(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String title = body.get("title");
        if (title == null || title.isBlank()) return Result.badRequest("title 不能为空");
        conversationStore.updateSessionTitle(id, title);
        return Result.ok(Map.of("title", title));
    }

    private Long getCurrentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof Long ? (Long) principal : 1L;
    }
}
