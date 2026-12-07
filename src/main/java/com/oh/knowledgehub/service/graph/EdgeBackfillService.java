package com.oh.knowledgehub.service.graph;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.oh.knowledgehub.entity.KbDocEdge;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.KbDocEdgeMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 边回填服务 —— 遍历已有文档解析 [[wikilink]]，批量建边。
 *
 * <p>在 Phase 2 集成之前创建的文档从未触发 wikilink 解析，
 * 此服务用于一次性补全所有已有文档的图边。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EdgeBackfillService {

    private final KbPersonalDocMapper personalDocMapper;
    private final KbDocEdgeMapper edgeMapper;
    private final WikilinkParser wikilinkParser;

    /**
     * 回填指定 workspace 下所有个人文档的图边。
     */
    @Transactional
    public BackfillResult backfill() {
        List<KbPersonalDoc> allDocs = personalDocMapper.selectList(
                Wrappers.lambdaQuery(KbPersonalDoc.class));

        int total = allDocs.size();
        int created = 0;
        int skipped = 0;

        for (KbPersonalDoc doc : allDocs) {
            long before = edgeMapper.selectCount(Wrappers.emptyWrapper());
            wikilinkParser.parseAndCreateEdges(doc, personalDocMapper, edgeMapper);
            long after = edgeMapper.selectCount(Wrappers.emptyWrapper());

            if (after > before) {
                created += (int) (after - before);
                log.info("Backfill: doc #{} '{}' created {} edge(s)", doc.getId(), doc.getTitle(), after - before);
            } else {
                skipped++;
            }
        }

        log.info("Backfill complete: {} docs, {} edges created, {} skipped", total, created, skipped);
        return new BackfillResult(total, created, skipped);
    }

    @Data
    @AllArgsConstructor
    public static class BackfillResult {
        private int totalDocs;
        private int edgesCreated;
        private int skipped;
    }
}
