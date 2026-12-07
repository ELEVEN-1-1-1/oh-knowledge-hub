package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 个人数仓：文档元数据与评估表
 */
@Data
@TableName("t_doc_meta")
public class DocMeta {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联文档ID（自由区或知识库） */
    private Long docId;

    /** ODS/EVALUATING/ADMITTED/DORMANT */
    private String stage;

    /** 元数据（受控词表字段） */
    private String metaJson;

    /** 当前总分 0~1 */
    private BigDecimal scoreTotal;

    /** 各维度分 {relevance,novelty,actionability,trust,timeliness} */
    private String scoreBreakdown;

    /** 字段级置信度汇总 */
    private BigDecimal confidence;

    /** 信号源权重快照 {rule,source,vector,llm} */
    private String signalWeights;

    /** computed/manual/manual_reverted */
    private String scoreOrigin;

    /** 手动修改后的分数 */
    private BigDecimal manualScore;

    /** 理想分数（算法监督信号） */
    private BigDecimal idealScore;

    /** 理想分数备注 */
    private String idealNotes;

    /** 理想分数填写时间 */
    private LocalDateTime idealAt;

    /** 反馈标注次数 */
    private Integer feedbackCount;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
