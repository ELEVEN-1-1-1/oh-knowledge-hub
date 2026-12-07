package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 每日健康数据记录 —— 从 Intervals.icu API 拉取的日度汇总数据。
 *
 * <p>每天一条记录，包含身体数据（心率、睡眠、步数）和
 * 日记提取数据（压力、情绪、归因）。
 */
@Data
@TableName("t_health_daily")
public class HealthDaily {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 数据日期 */
    private LocalDate date;

    /** 用户 ID */
    private Long userId;

    // ===== 身体数据（Intervals.icu） =====
    /** 静息心率（bpm） */
    private Integer restingHr;
    /** 睡眠时长（秒） */
    private Integer sleepSecs;
    /** 华为睡眠综合评分（0-100） */
    private Double sleepScore;
    /** 华为睡眠质量等级（1-4，越低越好） */
    private Integer sleepQuality;
    /** 每日步数 */
    private Integer steps;

    // ===== 主观数据（日记 LLM 提取） =====
    /** 主观压力（1-5） */
    private Integer pressure;
    /** 一到三个词的核心情绪标签 */
    private String emotion;
    /** 压力或情绪的主要来源 */
    private String attribution;

    /** 今日待办，换行分隔 */
    private String plannedTasks;

    // ===== 系统字段 =====
    /** 每日卡片是否已生成 */
    private Boolean cardGenerated;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
