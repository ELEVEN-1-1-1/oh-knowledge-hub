package com.oh.knowledgehub.service.health;

import com.oh.knowledgehub.config.KbProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每日定时从 Intervals.icu 拉取健康数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntervalsIcuSyncTask {

    private final IntervalsIcuSyncService syncService;

    @Scheduled(cron = "0 0 8,20 * * ?")
    public void sync() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        log.info("[IntervalsSyncTask] 定时同步触发: {}", yesterday);
        int count = syncService.syncRange(yesterday, yesterday, 1L);
        log.info("[IntervalsSyncTask] 同步完成, 写入 {} 条", count);
    }
}
