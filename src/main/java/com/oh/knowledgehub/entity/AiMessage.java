package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 对话消息 — 原始对话永不丢失
 */
@Data
@TableName("t_ai_message")
public class AiMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属会话 */
    private Long sessionId;

    /** 发送者：USER / ASSISTANT / SYSTEM；SQL Server 保留字，需方括号转义 */
    @TableField("[role]")
    private String role;

    /** 消息全文 */
    private String content;

    /** 图片 URL 列表（JSON 数组） */
    private String imageUrls;

    /** 本条消息的 token 估算 */
    private Integer tokenCount;

    /** 关联项目（项目伴生模式） */
    private Long projectId;

    /** 消息序号，会话内自增 */
    private Integer seq;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
