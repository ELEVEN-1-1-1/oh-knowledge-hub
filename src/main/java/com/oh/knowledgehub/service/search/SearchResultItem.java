package com.oh.knowledgehub.service.search;

import lombok.Data;

import java.util.Map;

/**
 * 搜索结果单项。
 */
@Data
public class SearchResultItem {
    private Long docId;
    private String title;
    private String status;
    private String trustLevel;
    private double score;
    private String evidence;
    private Map<String, Object> scoreBreakdown;
    private String createSafety;
}
