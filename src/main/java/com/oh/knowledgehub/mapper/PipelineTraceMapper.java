package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.PipelineTrace;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * PipelineTrace Mapper —— 读写 t_pipeline_trace 表。
 *
 * <p>BaseMapper 提供基础的 insert / updateById / selectById / selectList，
 * 这里只扩展了一个按触发来源查询的方法，用于前端按 session 查看生产过程。
 */
@Mapper
public interface PipelineTraceMapper extends BaseMapper<PipelineTrace> {

    /**
     * 按触发来源查询所有 trace 记录。
     * 例如传入 "session:12" 可以查到该 session 触发的所有整编记录。
     */
    @Select("SELECT * FROM t_pipeline_trace WHERE trigger_source = #{triggerSource} ORDER BY created_at DESC")
    List<PipelineTrace> selectByTriggerSource(String triggerSource);
}
