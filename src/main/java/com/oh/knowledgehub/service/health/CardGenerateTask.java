package com.oh.knowledgehub.service.health;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每天 22:05 生成昨天的每日状态卡片（等日记提取和身体健康数据都入库后再生成）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CardGenerateTask {

    private final CardGenerateService cardService;

    @Scheduled(cron = "0 5 22 * * ?")
    public void generate() {
        // 生成昨天的卡片——因为当天的日记提取在 22:00 才完成
        LocalDate yesterday = LocalDate.now().minusDays(1);
        log.info("[CardGenTask] 触发卡片生成: {}", yesterday);
        cardService.generate(yesterday, 1L);
    }
}
