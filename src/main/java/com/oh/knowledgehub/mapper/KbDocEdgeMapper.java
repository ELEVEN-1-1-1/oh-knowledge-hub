package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.KbDocEdge;
import org.apache.ibatis.annotations.Mapper;

/**
 * 图谱边 Mapper —— 读写 t_kb_doc_edge 表。
 */
@Mapper
public interface KbDocEdgeMapper extends BaseMapper<KbDocEdge> {
}
