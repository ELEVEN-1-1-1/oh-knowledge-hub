package com.oh.knowledgehub.signal;

import com.oh.knowledgehub.entity.User;
import com.oh.knowledgehub.mapper.UserMapper;
import com.oh.knowledgehub.service.memory.FactExtractService;
import com.oh.knowledgehub.service.memory.FileCompileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记忆 tick 调度器 — 兜底定期执行 + 健康检查
 *
 * <p>主要触发由 MemoryTrigger 的 notifyTurn / notifySessionEnd 驱动。
 * 此调度器作为兜底，每小时检查一次：
 * <ol>
 *   <li>如果当天还没有执行过每日任务 → 触发完整编译链</li>
 *   <li>定期健康检查（连续失败跟踪）</li>
 * </ol>
 *
 * <p>参考 Hanako：轮次/事件触发为主，定时为兜底。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MemoryTickScheduler {

    private final FactExtractService factExtractService;
    private final FileCompileService fileCompileService;
    private final UserMapper userMapper;

    /** 每日任务状态跟踪 */
    private volatile String lastDailyDate = "";

    /** 每个步骤的健康状态 */
    private final Map<String, StepHealth> health = new ConcurrentHashMap<>();

    private static final String STEP_EXTRACT = "extractFacts";
    private static final String STEP_COMPILE = "compileAll";

    @Scheduled(fixedRate = 3_600_000)
    public void tick() {
        String today = LocalDate.now().toString();
        if (today.equals(lastDailyDate)) return;

        List<User> allUsers = userMapper.selectList(null);
        for (User user : allUsers) {
            try {
                factExtractService.extractFacts(user.getId());
                markSuccess(STEP_EXTRACT);
            } catch (Exception e) {
                log.warn("[Memory] extractFacts failed for user={}: {}", user.getId(), e.getMessage());
                markFailure(STEP_EXTRACT, e.getMessage());
            }

            try {
                fileCompileService.compileAll(user.getId());
                markSuccess(STEP_COMPILE);
            } catch (Exception e) {
                log.warn("[Memory] compileAll failed for user={}: {}", user.getId(), e.getMessage());
                markFailure(STEP_COMPILE, e.getMessage());
            }
        }
        lastDailyDate = today;
    }

    /** 返回每步的健康状态 */
    public Map<String, StepHealth> getHealth() {
        return Map.copyOf(health);
    }

    private void markSuccess(String step) {
        health.put(step, new StepHealth(
                LocalDateTime.now().toString(), null, null, 0));
    }

    private void markFailure(String step, String msg) {
        StepHealth prev = health.get(step);
        int failCount = (prev != null) ? prev.failCount + 1 : 1;
        health.put(step, new StepHealth(
                prev != null ? prev.lastSuccessAt : null,
                LocalDateTime.now().toString(),
                msg,
                failCount));
        log.warn("[Memory] {} failed (count={}): {}", step, failCount, msg);
    }

    /** 单步健康状态快照 */
    public record StepHealth(
            String lastSuccessAt,
            String lastErrorAt,
            String lastErrorMsg,
            int failCount
    ) {}
}
