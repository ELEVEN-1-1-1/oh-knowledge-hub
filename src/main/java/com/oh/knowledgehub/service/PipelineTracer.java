package com.oh.knowledgehub.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oh.knowledgehub.entity.PipelineTrace;
import com.oh.knowledgehub.mapper.PipelineTraceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pipeline 执行轨迹追踪器 —— 记录每次自动触发的每一步执行情况。
 *
 * <p>使用方式：
 *   tracer.start("knowledge", "session:12", userId);
 *   tracer.step("extract", "completed", "提取了 3 条", 3400);
 *   tracer.end("completed");
 *
 * <p>前端"查看生产过程"功能读 t_pipeline_trace 表的数据，
 * 按时间轴展示每一步的状态和摘要。
 *
 * <p>每个线程独立维护自己的 trace 上下文（ThreadLocal），
 * 多个 pipeline 同时跑不会互相干扰。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PipelineTracer {

    private final PipelineTraceMapper traceMapper;
    private final ObjectMapper objectMapper;

    /** 每个线程持有自己的 trace 实例，防并发干扰 */
    private final ThreadLocal<PipelineTrace> currentTrace = new ThreadLocal<>();

    /**
     * 启动一个新的 trace 记录。
     */
    public void start(String pipelineType, String triggerSource, Long userId) {
        PipelineTrace trace = new PipelineTrace();
        trace.setPipelineType(pipelineType);
        trace.setTriggerSource(triggerSource);
        trace.setTriggerUserId(userId);
        trace.setStatus("running");
        trace.setSteps("[]");
        trace.setTotalDurationMs(0);
        trace.setTotalTokens(0);
        trace.setCreatedAt(LocalDateTime.now());
        traceMapper.insert(trace);

        currentTrace.set(trace);
        log.debug("[Tracer] 开始追踪: type={}, source={}", pipelineType, triggerSource);
    }

    /**
     * 追加一个执行步骤。
     *
     * @param name      步骤名称（如 extract / classify / rewrite）
     * @param status    状态（completed / failed / skipped）
     * @param summary   操作摘要
     * @param durationMs 耗时（毫秒）
     */
    public void step(String name, String status, String summary, long durationMs) {
        PipelineTrace trace = currentTrace.get();
        if (trace == null) {
            log.warn("[Tracer] step() 调用了但没有正在执行的 trace，请先调 start()");
            return;
        }

        try {
            List<Map<String, Object>> steps = objectMapper.readValue(
                    trace.getSteps(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)
            );

            Map<String, Object> step = new HashMap<>();
            step.put("name", name);
            step.put("status", status);
            step.put("summary", summary);
            step.put("duration_ms", durationMs);
            step.put("timestamp", LocalDateTime.now().toString());
            steps.add(step);

            trace.setSteps(objectMapper.writeValueAsString(steps));
            trace.setTotalDurationMs(trace.getTotalDurationMs() + (int) durationMs);
            traceMapper.updateById(trace);

            log.debug("[Tracer]   └─ {}: {} ({}ms)", name, summary, durationMs);
        } catch (JsonProcessingException e) {
            log.error("[Tracer] steps JSON 解析失败", e);
        }
    }

    /**
     * 结束 trace 记录，标记最终状态。
     */
    public void end(String status) {
        PipelineTrace trace = currentTrace.get();
        if (trace == null) return;

        trace.setStatus(status);
        trace.setCompletedAt(LocalDateTime.now());
        traceMapper.updateById(trace);

        currentTrace.remove();
        log.debug("[Tracer] 追踪结束: status={}, 总耗时={}ms", status, trace.getTotalDurationMs());
    }

    /**
     * 轻量单步记录 —— 不需要 start/end 的开销。
     * 适用于 L2 分诊这种单步就结束的场景。
     */
    public void trace(String triggerSource, String name, String status, String summary) {
        try {
            PipelineTrace trace = new PipelineTrace();
            trace.setPipelineType("l2_triage");
            trace.setTriggerSource(triggerSource);
            trace.setStatus(status);
            trace.setTotalDurationMs(0);
            trace.setCreatedAt(LocalDateTime.now());
            trace.setCompletedAt(LocalDateTime.now());

            List<Map<String, Object>> steps = new ArrayList<>();
            Map<String, Object> step = new HashMap<>();
            step.put("name", name);
            step.put("status", status);
            step.put("summary", summary);
            steps.add(step);
            trace.setSteps(objectMapper.writeValueAsString(steps));

            traceMapper.insert(trace);
        } catch (JsonProcessingException e) {
            log.error("[Tracer] 轻量记录 JSON 解析失败", e);
        }
    }
}
