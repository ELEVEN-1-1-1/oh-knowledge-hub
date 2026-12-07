package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识图谱边 —— 记录两篇文档之间的关联关系。
 *
 * <p>三种建边方式：
 *   1. wikilink（入库时自动解析 [[slug]]）
 *   2. 用户手动关联
 *   3. 系统自动检测（向量相似度 > 0.9）
 */
@Data
@TableName("t_kb_doc_edge")
public class KbDocEdge {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 源文档 ID */
    private Long srcDocId;

    /** 目标文档 ID */
    private Long dstDocId;

    /** 关系类型 */
    private String relation;

    /** 边来源：wikilink / manual / auto_detect */
    private String source;

    /** 创建者（手动关联时记录） */
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
