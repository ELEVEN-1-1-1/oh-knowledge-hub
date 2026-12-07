package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 个人数仓：维度权重版本
 */
@Data
@TableName("t_score_weight")
public class ScoreWeight {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 版本号 */
    private Integer version;

    /** {relevance,novelty,actionability,trust,timeliness} */
    private String weights;

    /** 拟合所用样本数 */
    private Integer sampleCnt;

    /** 拟合均方误差 */
    private BigDecimal mse;

    private LocalDateTime createdAt;

    /** 当前生效版本 */
    private Integer active;
}
