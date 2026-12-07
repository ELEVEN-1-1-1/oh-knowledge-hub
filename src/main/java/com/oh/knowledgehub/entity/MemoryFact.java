package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 跨会话记忆 — 原子事实
 *
 * <p>从对话中提取的元事实，按标签检索，置顶事实始终返回。
 * 由 MemoryTickScheduler 定时 tick 中的 factExtract 步骤写入。
 */
@Data
@TableName("t_memory_fact")
public class MemoryFact {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属用户 */
    private Long userId;

    /** 原子事实内容 */
    private String fact;

    /** 逗号分隔的标签 */
    private String tags;

    /** 来源会话 ID */
    private Long sourceSession;

    /** 置顶标记，1=始终返回 */
    private Integer pinned;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
