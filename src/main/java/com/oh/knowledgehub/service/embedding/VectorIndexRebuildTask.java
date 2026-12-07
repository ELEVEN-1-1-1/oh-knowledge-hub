package com.oh.knowledgehub.service.embedding;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.EmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 每天凌晨全量重建向量索引，清除僵尸 ID。
 * <p>
 * 作为 {@link VectorIndexManager#remove} 的兜底：即使删除时漏调 remove，
 * 第二天索引也会自动恢复一致。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorIndexRebuildTask {

    private final KbPersonalDocMapper personalDocMapper;
    private final EmbeddingService embeddingService;
    private final VectorIndexManager vectorIndexManager;

    @Scheduled(cron = "0 0 3 * * ?") // 每天凌晨 3 点
    public void rebuild() {
        log.info("[VectorIndexRebuild] 开始全量重建向量索引...");
        long start = System.currentTimeMillis();

        try {
            List<KbPersonalDoc> allDocs = personalDocMapper.selectList(
                    Wrappers.lambdaQuery(KbPersonalDoc.class));

            List<VectorIndexManager.DocVector> docs = new ArrayList<>();
            int skippedEmpty = 0;

            for (KbPersonalDoc doc : allDocs) {
                if (doc.getContentMd() == null || doc.getContentMd().isBlank()) {
                    skippedEmpty++;
                    continue;
                }
                float[] vector = embeddingService.embed(doc.getContentMd());
                docs.add(new VectorIndexManager.DocVector(doc.getId(), vector));
            }

            vectorIndexManager.rebuildAll(docs);

            long elapsed = System.currentTimeMillis() - start;
            log.info("[VectorIndexRebuild] 完成: {} docs, 跳过 {} 空文档, 耗时 {} ms",
                    docs.size(), skippedEmpty, elapsed);
        } catch (Exception e) {
            log.error("[VectorIndexRebuild] 重建失败: {}", e.getMessage(), e);
        }
    }
}
