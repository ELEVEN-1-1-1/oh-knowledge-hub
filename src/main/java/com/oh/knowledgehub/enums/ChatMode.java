package com.oh.knowledgehub.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import lombok.Getter;

/**
 * AI 对话模式
 */
@Getter
public enum ChatMode {
    GENERAL("GENERAL", "通用对话"),
    PROJECT_COMPANION("PROJECT_COMPANION", "项目伴生模式");

    @EnumValue
    private final String code;
    private final String label;

    ChatMode(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
