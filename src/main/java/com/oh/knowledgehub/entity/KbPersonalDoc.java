package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 个人知识文档
 */
@Data
@TableName("t_kb_personal_doc")
public class KbPersonalDoc {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属用户 */
    private Long userId;

    /** 标题 */
    private String title;

    /** Markdown 全文 */
    private String contentMd;

    /** 摘要/缩略 */
    private String summary;

    /** 分类标签，逗号分隔 */
    private String tags;

    /** 分类 */
    private String category;

    /** 向量 ID（Milvus 中对应向量） */
    private String vectorId;

    /** MinIO 上 .md 文件路径 */
    private String minioPath;

    /** 状态：DRAFT / PUBLISHED / ARCHIVED */
    private String status;

    /** 来源会话 ID（若由对话整编产生） */
    private Long sourceSessionId;

    /** 来源消息 ID */
    private Long sourceMessageId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
