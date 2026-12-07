package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 每日健康数据记录 —— 从华为 Health Kit 定时拉取的原始数据。
 *
 * <p>每天一条记录，包含心率、睡眠、步数、血氧等结构化数据。
 * 同时会将格式化摘要写入一条 KbPersonalDoc（DRAFT），
 * 供 AI 对话时引用。
 */
@Data
@TableName("t_health_record")
public class HealthRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 数据日期 */
    private LocalDate recordDate;

    /** 用户 ID */
    private Long userId;

    // ===== 心率 =====
    /** 静息心率（bpm） */
    private Integer restingHeartRate;
    /** 平均心率（bpm） */
    private Integer avgHeartRate;
    /** 最高心率（bpm） */
    private Integer maxHeartRate;
    /** 最低心率（bpm） */
    private Integer minHeartRate;

    // ===== 睡眠 =====
    /** 入睡时间 */
    private String sleepStart;
    /** 醒来时间 */
    private String sleepEnd;
    /** 深睡时长（分钟） */
    private Integer deepSleepMinutes;
    /** 浅睡时长（分钟） */
    private Integer lightSleepMinutes;
    /** REM 时长（分钟） */
    private Integer remSleepMinutes;

    // ===== 活动 =====
    /** 步数 */
    private Integer steps;
    /** 距离（米） */
    private Integer distanceMeters;

    // ===== 血氧 =====
    /** 平均血氧（%） */
    private Integer avgSpo2;
    /** 最低血氧（%） */
    private Integer minSpo2;

    // ===== 压力 =====
    /** 平均压力指数（0-100） */
    private Integer avgStress;

    /** 原始 JSON（从 Health Kit 返回的完整数据，用于调试） */
    private String rawJson;

    /** 对应的知识库文档 ID（格式化的健康日报） */
    private Long docId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
