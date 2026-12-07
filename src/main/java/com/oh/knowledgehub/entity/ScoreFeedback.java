package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 个人数仓：分数反馈历史（修改轨迹）
 */
@Data
@TableName("t_score_feedback")
public class ScoreFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 文档ID */
    private Long docId;

    /** dimension/total/ideal */
    private String field;

    /** field=dimension 时记录维度名 */
    private String dimension;

    /** 旧值 */
    private BigDecimal oldValue;

    /** 新值 */
    private BigDecimal newValue;

    private LocalDateTime createdAt;
}
