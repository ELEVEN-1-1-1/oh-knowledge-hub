package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.oh.knowledgehub.enums.ChatMode;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 对话会话
 */
@Data
@TableName("t_ai_session")
public class AiSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户 */
    private Long userId;

    /** 对话模式：GENERAL / PROJECT_COMPANION */
    private ChatMode mode;

    /** 伴生模式下关联的项目 ID */
    private Long projectId;

    /** 会话标题（可由 LLM 自动生成） */
    private String title;

    /** 会话摘要，由 LLM 在每次回复后增量更新 */
    private String summary;

    /** 是否置顶 */
    @TableField("pinned")
    private Boolean pinned;

    /** 累计 token 数 */
    private Long totalTokens;

    /** 会话状态：ACTIVE / ARCHIVED / CLOSED */
    private String status;

    /** 最后活跃时间，用于 IdleCurationScheduler 判断闲置 */
    private LocalDateTime lastActiveAt;

    /** 轮次计数，每次用户发消息 +1 */
    private Integer turnCount;

    /** 是否已执行过会话级提取 (curation) */
    private Boolean curated;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
