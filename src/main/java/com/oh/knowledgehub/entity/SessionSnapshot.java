package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话摘要快照 — 用于判断 session 是否有新内容
 *
 * <p>每 10 分钟 tick 扫描时，对比当前摘要与 last_summary，
 * 有变化才触发 LLM 事实提取，避免无效调用。
 */
@Data
@TableName("t_session_snapshot")
public class SessionSnapshot {

    /** 会话 ID（与 t_ai_session 主键一致） */
    @TableId
    private Long sessionId;

    /** 归属用户 */
    private Long userId;

    /** 上次编译时的摘要快照 */
    private String lastSummary;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
