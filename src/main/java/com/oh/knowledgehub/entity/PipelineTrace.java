package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Pipeline 执行轨迹 —— 记录一次自动触发的完整执行过程。
 *
 * <p>每条记录对应一次 trigger 调用，steps 字段以 JSON 数组形式
 * 存储每一步的名称、耗时、状态、输入输出摘要。
 * 前端"查看生产过程"功能读这个表。
 */
@Data
@TableName("t_pipeline_trace")
public class PipelineTrace {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** pipeline 类型：knowledge / insight / skill / noise */
    private String pipelineType;

    /** 触发来源，格式 "session:{sessionId}" */
    private String triggerSource;

    /** 触发用户 ID */
    private Long triggerUserId;

    /** 执行状态：running / completed / failed / partial */
    private String status;

    /**
     * 步骤明细，JSON 数组。
     * 每个元素包含：
     *   name:       步骤名（如 extract / classify / rewrite）
     *   status:     状态（completed / failed / skipped）
     *   durationMs: 耗时（毫秒）
     *   tokensUsed: token 消耗（仅 LLM 步骤）
     *   model:      使用的模型
     *   summary:    操作摘要
     */
    private String steps;

    /** 总耗时（毫秒） */
    private Integer totalDurationMs;

    /** 总 token 消耗（仅 LLM 步骤合计） */
    private Integer totalTokens;

    /** 错误信息（仅 failed 时不为空） */
    private String errorMessage;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 完成时间 */
    private LocalDateTime completedAt;
}
