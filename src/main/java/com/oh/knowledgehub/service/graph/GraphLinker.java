package com.oh.knowledgehub.service.graph;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.oh.knowledgehub.entity.KbDocEdge;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.KbDocEdgeMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 图谱链路管理 —— 处理边的增删查。
 *
 * <p>三种建边方式统一入口：
 *   1. wikilink（入库时自动解析）
 *   2. 用户手动关联（前端按钮触发）
 *   3. 系统自动检测（向量相似度定时任务）
 */
@Component
@RequiredArgsConstructor
public class GraphLinker {

    private final KbDocEdgeMapper edgeMapper;
    private final KbPersonalDocMapper docMapper;
    private final WikilinkParser wikilinkParser;

    /**
     * 文档入库时自动解析 wikilink 并建边。
     */
    public void linkOnSave(KbPersonalDoc doc) {
        wikilinkParser.parseAndCreateEdges(doc, docMapper, edgeMapper);
    }

    /**
     * 用户手动关联两篇文档。
     */
    public void manualLink(Long srcDocId, Long dstDocId, String relation, Long userId) {
        KbDocEdge edge = new KbDocEdge();
        edge.setSrcDocId(srcDocId);
        edge.setDstDocId(dstDocId);
        edge.setRelation(relation);
        edge.setSource("manual");
        edge.setCreatedBy(userId);
        edgeMapper.insert(edge);
    }

    /**
     * 查询文档的所有出边（引用了哪些文档）。
     */
    public List<KbDocEdge> getOutgoingEdges(Long docId) {
        return edgeMapper.selectList(
                new LambdaQueryWrapper<KbDocEdge>().eq(KbDocEdge::getSrcDocId, docId));
    }

    /**
     * 查询文档的所有入边（被哪些文档引用）。
     */
    public List<KbDocEdge> getIncomingEdges(Long docId) {
        return edgeMapper.selectList(
                new LambdaQueryWrapper<KbDocEdge>().eq(KbDocEdge::getDstDocId, docId));
    }

    /**
     * 断开关联（物理删除边）。
     */
    public void unlink(Long edgeId) {
        edgeMapper.deleteById(edgeId);
    }
}
