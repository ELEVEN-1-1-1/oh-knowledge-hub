package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.HealthDaily;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.HealthDailyMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.health.HealthDataImportService;
import com.oh.knowledgehub.service.health.IntervalsIcuSyncService;
import com.oh.knowledgehub.service.health.PlanCardGenerateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
@Tag(name = "健康状况", description = "每日健康数据查询")
public class HealthController {

    private final HealthDailyMapper healthDailyMapper;
    private final KbPersonalDocMapper personalDocMapper;
    private final HealthDataImportService importService;
    private final IntervalsIcuSyncService intervalsSyncService;
    private final PlanCardGenerateService planCardService;

    private Long getCurrentUserId() {
        try {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Long) {
                return (Long) auth.getPrincipal();
            }
        } catch (Exception ignored) {}
        return 1L;
    }

    @Operation(summary = "获取指定日期范围的每日健康数据")
    @GetMapping("/daily")
    public Result<?> getDaily(
            @RequestParam(defaultValue = "") String from,
            @RequestParam(defaultValue = "") String to) {

        Long userId = getCurrentUserId();
        LocalDate fromDate = from.isBlank() ? LocalDate.now().minusDays(7) : LocalDate.parse(from);
        LocalDate toDate = to.isBlank() ? LocalDate.now() : LocalDate.parse(to);

        // 用 MyBatis-Plus LambdaQueryWrapper
        List<HealthDaily> list = healthDailyMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<HealthDaily>()
                        .eq(HealthDaily::getUserId, userId)
                        .between(HealthDaily::getDate, fromDate, toDate)
                        .orderByAsc(HealthDaily::getDate)
        );

        // 基线
        Double baselineHr = healthDailyMapper.calcBaselineRestingHr(userId);
        Double baselineSleep = healthDailyMapper.calcBaselineSleepScore(userId);
        int recordCount = healthDailyMapper.countRecords(userId);

        Map<String, Object> result = new HashMap<>();
        result.put("records", list);
        result.put("baselineHr", baselineHr != null ? Math.round(baselineHr) : null);
        result.put("baselineSleep", baselineSleep != null ? Math.round(baselineSleep) : null);
        result.put("recordCount", recordCount);

        return Result.ok(result);
    }

    @Operation(summary = "导入华为健康 JSON 文件")
    @PostMapping("/import")
    public Result<?> importJson(@RequestParam("file") MultipartFile file) {
        Long userId = getCurrentUserId();
        if (file.isEmpty()) {
            return Result.badRequest("文件为空");
        }
        HealthDataImportService.ImportResult result = importService.importJson(file, userId);
        Map<String, Object> data = new HashMap<>();
        data.put("totalRecords", result.totalRecords());
        data.put("daysSaved", result.daysSaved());
        data.put("errors", result.errors());
        return Result.ok(data);
    }

    @Operation(summary = "保存某天的待办列表")
    @PutMapping("/daily/{date}/tasks")
    public Result<?> saveTasks(@PathVariable String date, @RequestBody Map<String, String> body) {
        Long userId = getCurrentUserId();
        LocalDate d = LocalDate.parse(date);
        HealthDaily hd = healthDailyMapper.findByDate(userId, d);
        if (hd == null) {
            hd = new HealthDaily();
            hd.setUserId(userId);
            hd.setDate(d);
            healthDailyMapper.insert(hd);
        }
        hd.setPlannedTasks(body.get("plannedTasks"));
        healthDailyMapper.updateById(hd);
        return Result.ok(Map.of("date", date, "saved", true));
    }

    @Operation(summary = "获取指定日期完整健康数据（含待办，供行程页使用）")
    @GetMapping("/daily/{date}")
    public Result<?> getDateData(@PathVariable String date) {
        Long userId = getCurrentUserId();
        LocalDate d = LocalDate.parse(date);
        HealthDaily hd = healthDailyMapper.findByDate(userId, d);

        Map<String, Object> result = new HashMap<>();
        result.put("record", hd);
        // 基线
        Double baselineHr = healthDailyMapper.calcBaselineRestingHr(userId);
        Double baselineSleep = healthDailyMapper.calcBaselineSleepScore(userId);
        result.put("baselineHr", baselineHr != null ? Math.round(baselineHr) : null);
        result.put("baselineSleep", baselineSleep != null ? Math.round(baselineSleep) : null);
        return Result.ok(result);
    }

    @Operation(summary = "获取指定日期的行程方案卡")
    @GetMapping("/daily/{date}/plan-card")
    public Result<?> getPlanCard(@PathVariable String date) {
        Long userId = getCurrentUserId();
        // 从知识库中按标题查找当天的行程方案
        String title = "行程方案 " + date;
        KbPersonalDoc doc = personalDocMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KbPersonalDoc>()
                        .eq(KbPersonalDoc::getUserId, userId)
                        .eq(KbPersonalDoc::getTitle, title)
        );
        if (doc == null) {
            return Result.ok(Map.of("found", false));
        }
        return Result.ok(Map.of("found", true, "content", doc.getContentMd(), "id", doc.getId()));
    }

    @Operation(summary = "生成行程方案卡")
    @PostMapping("/daily/{date}/generate-plan")
    public Result<?> generatePlan(@PathVariable String date) {
        Long userId = getCurrentUserId();
        LocalDate d = LocalDate.parse(date);
        String card = planCardService.generate(d, userId);
        if (card == null) {
            return Result.ok(Map.of("generated", false, "reason", "该日期无待办数据"));
        }
        return Result.ok(Map.of("generated", true, "content", card));
    }

    @Operation(summary = "手动触发 Intervals.icu 数据拉取")
    @PostMapping("/sync")
    public Result<?> syncIntervals(@RequestBody(required = false) Map<String, String> body) {
        Long userId = getCurrentUserId();
        LocalDate date = LocalDate.now().minusDays(1);
        if (body != null && body.containsKey("date")) {
            date = LocalDate.parse(body.get("date"));
        }
        // 拉取最近7天
        LocalDate from = date.minusDays(6);
        int count = intervalsSyncService.syncRange(from, date, userId);
        return Result.ok(Map.of("synced", count, "from", from.toString(), "to", date.toString()));
    }
}
