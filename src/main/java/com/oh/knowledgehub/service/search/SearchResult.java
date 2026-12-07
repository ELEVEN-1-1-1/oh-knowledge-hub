package com.oh.knowledgehub.service.search;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 搜索结果包装。
 */
@Data
@AllArgsConstructor
public class SearchResult {
    private String query;
    private List<SearchResultItem> items;
}
