package com.oh.knowledgehub.service.curation;

import com.oh.knowledgehub.entity.KbOrgDoc;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.enums.ReviewStatus;
import com.oh.knowledgehub.service.graph.GraphLinker;
import com.oh.knowledgehub.mapper.KbOrgDocMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.EmbeddingService;
import com.oh.knowledgehub.service.MarkdownVault;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 入库路由器 — 根据传入的目标将改写结果写入对应库。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Router {

    private final KbPersonalDocMapper personalDocMapper;
    private final KbOrgDocMapper orgDocMapper;
    private final EmbeddingService embeddingService;
    private final MarkdownVault markdownVault;
    private final GraphLinker graphLinker;

    @Transactional
    public KbPersonalDoc routeToPersonal(Rewriter.RewrittenItem item,
                                          Long sessionId, Long userId) {
        KbPersonalDoc doc = new KbPersonalDoc();
        doc.setUserId(userId);
        doc.setTitle(item.title());
        doc.setContentMd(item.content());
        doc.setSummary(item.summary() != null ? item.summary() : item.title());
        doc.setTags(item.tags() != null ? String.join(",", item.tags()) : "ai-extracted");
        doc.setCategory("Crucible/原矿");
        doc.setStatus("PUBLISHED");
        doc.setSourceSessionId(sessionId);
        personalDocMapper.insert(doc);

        float[] vector = embeddingService.embed(item.content());
        embeddingService.insertVector(vector, doc.getId());
        doc.setVectorId("faiss-" + doc.getId());

        String minioPath = String.format("personal/%d/docs/%d.md", userId, doc.getId());
        markdownVault.mirrorToMinio(minioPath, item.content());
        doc.setMinioPath(minioPath);
        personalDocMapper.updateById(doc);

        graphLinker.linkOnSave(doc);
        log.info("Routed to personal doc #{}: {}", doc.getId(), doc.getTitle());
        return doc;
    }

    @Transactional
    public KbOrgDoc routeToOrg(Rewriter.RewrittenItem item,
                                Long sessionId, Long userId) {
        KbOrgDoc doc = new KbOrgDoc();
        doc.setOrgId(1L);
        doc.setTitle(item.title());
        doc.setContentMd(item.content());
        doc.setSummary(item.summary() != null ? item.summary() : item.title());
        doc.setTags(item.tags() != null ? String.join(",", item.tags()) : "ai-extracted");
        doc.setProposerId(userId);
        doc.setReviewStatus(ReviewStatus.APPROVED);
        doc.setFaqPriority(false);
        orgDocMapper.insert(doc);

        float[] vector = embeddingService.embed(item.content());
        embeddingService.insertVector(vector, doc.getId());
        doc.setVectorId("faiss-org-" + doc.getId());
        orgDocMapper.updateById(doc);

        log.info("Routed to org doc #{}: {}", doc.getId(), doc.getTitle());
        return doc;
    }
}
