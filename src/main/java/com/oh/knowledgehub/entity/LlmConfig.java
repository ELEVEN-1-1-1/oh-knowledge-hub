package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_llm_config")
public class LlmConfig {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String provider;
    private String apiType;
    private String apiKeyEncrypted;
    private String baseUrl;
    private String chatModel;
    private String lightModel;
    private String heavyModel;
    private String visionModel;
    private Boolean visionEnabled;
    private String visionApiKeyEncrypted;
    private String visionBaseUrl;
    private String imageGenModel;
    private Boolean imageGenEnabled;
    private String voiceModel;
    private Boolean voiceEnabled;
    private String videoModel;
    private Boolean videoEnabled;
    private LocalDateTime updatedAt;
}
