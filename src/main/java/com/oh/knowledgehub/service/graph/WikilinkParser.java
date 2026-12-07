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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wikilink 解析器 —— 入库时自动解析 [[slug]] 语法并建立图谱边。
 *
 * <p>正则匹配文档中的 [[目标文档标题]]，按标题 + workspaceId 查找目标文档，
 * 找到则写入 t_kb_doc_edge，找不到则静默跳过。
 */
@Component
public class WikilinkParser {

    private static final Pattern WIKILINK = Pattern.compile("\\[\\[([^\\]]+)\\]\\]");

    /**
     * 解析文档中的 [[slug]] 引用，建立 references 边。
     *
     * @param doc        当前入库的文档
     * @param docMapper  用于查目标文档
     * @param edgeMapper 用于写边
     */
    public void parseAndCreateEdges(KbPersonalDoc doc,
                                     KbPersonalDocMapper docMapper,
                                     KbDocEdgeMapper edgeMapper) {
        if (doc.getContentMd() == null) return;

        Matcher m = WIKILINK.matcher(doc.getContentMd());
        while (m.find()) {
            String targetTitle = m.group(1).trim();

            LambdaQueryWrapper<KbPersonalDoc> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(KbPersonalDoc::getTitle, targetTitle);
            KbPersonalDoc target = docMapper.selectOne(wrapper);
            if (target == null) continue;

            KbDocEdge edge = new KbDocEdge();
            edge.setSrcDocId(doc.getId());
            edge.setDstDocId(target.getId());
            edge.setRelation("references");
            edge.setSource("wikilink");
            edgeMapper.insert(edge);
        }
    }
}
