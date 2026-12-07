package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.signal.MemoryTickScheduler;
import com.oh.knowledgehub.signal.MemoryTickScheduler.StepHealth;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 记忆系统健康检查接口
 */
@RestController
@RequestMapping("/api/v1/memory")
@RequiredArgsConstructor
public class MemoryHealthController {

    private final MemoryTickScheduler memoryTickScheduler;

    @GetMapping("/health")
    public Map<String, StepHealth> getHealth() {
        return memoryTickScheduler.getHealth();
    }
}
