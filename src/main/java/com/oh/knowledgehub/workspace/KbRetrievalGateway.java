package com.oh.knowledgehub.workspace;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.oh.knowledgehub.service.search.SearchResult;
import com.oh.knowledgehub.service.search.SearchResultItem;
import com.oh.knowledgehub.service.search.SearchService;
import com.oh.knowledgehub.service.EmbeddingService;
import com.oh.knowledgehub.entity.*;
import com.oh.knowledgehub.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 唯一检索入口
 *
 * <p>所有检索（RAG / FAQ / 图谱）必须经此网关。
 * <p>单用户模式：已移除工作区隔离，检索不再按 workspace 过滤。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KbRetrievalGateway {

    private final SearchService searchService;
    private final KbPersonalDocMapper personalDocMapper;
    private final KbOrgDocMapper orgDocMapper;
    private final EmbeddingService embeddingService;

    // ===================== 个人库 =====================

    public List<KbPersonalDoc> listPersonalDocs(Long userId,
                                                  String category, String sortBy, String sortDir) {
        return queryPersonal(personalDocMapper, userId, q -> {
            q.eq(KbPersonalDoc::getUserId, userId);
            if (category != null && !category.isBlank()) {
                q.likeRight(KbPersonalDoc::getCategory, category);
            }
            applySort(q, sortBy, sortDir);
        });
    }

    public List<Map<String, Object>> listPersonalCategories(Long userId) {
        return personalDocMapper.selectMaps(
                Wrappers.lambdaQuery(KbPersonalDoc.class)
                        .eq(KbPersonalDoc::getUserId, userId)
                        .select(KbPersonalDoc::getCategory));
    }

    private void applySort(LambdaQueryWrapper<KbPersonalDoc> q, String sortBy, String sortDir) {
        boolean asc = !"desc".equals(sortDir);
        if ("title".equals(sortBy)) {
            q.orderBy(true, asc, KbPersonalDoc::getTitle);
        } else if ("createdAt".equals(sortBy)) {
            q.orderBy(true, asc, KbPersonalDoc::getCreatedAt);
        } else {
            // 默认按更新时间倒序
            q.orderBy(true, false, KbPersonalDoc::getUpdatedAt);
        }
    }

    public List<KbPersonalDoc> searchPersonalDocs(Long userId, String keyword) {
        if (keyword == null || keyword.isBlank()) return List.of();

        // 统一检索引擎：向量 → 加权 → 图谱展开 → session 去重
        SearchResult result = searchService.search(keyword, userId);
        if (result.getItems().isEmpty()) return List.of();

        // 按搜索排序取完整文档
        List<Long> docIds = result.getItems().stream()
                .map(SearchResultItem::getDocId)
                .toList();
        Map<Long, KbPersonalDoc> docMap = personalDocMapper.selectBatchIds(docIds)
                .stream().collect(Collectors.toMap(KbPersonalDoc::getId, d -> d));

        List<KbPersonalDoc> sorted = new ArrayList<>();
        for (Long id : docIds) {
            KbPersonalDoc doc = docMap.get(id);
            if (doc != null) sorted.add(doc);
        }
        return sorted;
    }

    // ===================== 小组库 =====================

    public List<KbOrgDoc> listOrgDocs(Long userId) {
        return queryOrg(orgDocMapper, userId, q -> {});
    }

    // ===================== 内部 =====================

    private List<KbPersonalDoc> queryPersonal(
            KbPersonalDocMapper mapper, Long userId,
            java.util.function.Consumer<LambdaQueryWrapper<KbPersonalDoc>> additional) {
        LambdaQueryWrapper<KbPersonalDoc> wrapper = Wrappers.lambdaQuery();
        additional.accept(wrapper);
        return mapper.selectList(wrapper);
    }

    private List<KbOrgDoc> queryOrg(
            KbOrgDocMapper mapper, Long userId,
            java.util.function.Consumer<LambdaQueryWrapper<KbOrgDoc>> additional) {
        LambdaQueryWrapper<KbOrgDoc> wrapper = Wrappers.lambdaQuery();
        additional.accept(wrapper);
        return mapper.selectList(wrapper);
    }
}
