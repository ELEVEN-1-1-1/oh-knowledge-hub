package com.oh.knowledgehub.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import lombok.Getter;

/**
 * 评审状态
 *
 * <p>PENDING → 用户待审核
 * USER_APPROVED → 用户已通过，管理员待审核
 * APPROVED → 管理员已通过，已入库
 * REJECTED → 已驳回
 */
@Getter
public enum ReviewStatus {
    PENDING("PENDING", "待审核"),
    USER_APPROVED("USER_APPROVED", "用户已通过"),
    APPROVED("APPROVED", "已通过"),
    REJECTED("REJECTED", "已驳回");

    @EnumValue
    private final String code;
    private final String label;

    ReviewStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
