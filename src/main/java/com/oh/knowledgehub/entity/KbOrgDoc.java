package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.oh.knowledgehub.enums.ReviewStatus;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 小组知识文档 — 经审核后成为小组共享资产
 */
@Data
@TableName("t_kb_org_doc")
public class KbOrgDoc {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属组织 */
    private Long orgId;

    /** 标题 */
    private String title;

    /** Markdown 全文 */
    private String contentMd;

    /** 摘要 */
    private String summary;

    /** 分类标签 */
    private String tags;

    /** 提议人 */
    private Long proposerId;

    /** 审核人 */
    private Long reviewerId;

    /** 审核状态 */
    private ReviewStatus reviewStatus;

    /** 向量 ID */
    private String vectorId;

    /** MinIO 路径 */
    private String minioPath;

    /** 是否作为 FAQ 优先召回源 */
    private Boolean faqPriority;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
