package com.oh.knowledgehub.service.health;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每天 22:00 从当天日记中提取心理状态。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DiaryExtractTask {

    private final DiaryExtractService extractService;

    @Scheduled(cron = "0 0 22 * * ?")
    public void extract() {
        LocalDate today = LocalDate.now();
        log.info("[DiaryExtractTask] 触发日记提取: {}", today);
        extractService.extract(today, 1L);
    }
}
