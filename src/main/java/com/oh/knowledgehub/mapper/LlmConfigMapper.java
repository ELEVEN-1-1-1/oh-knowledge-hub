package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.LlmConfig;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LlmConfigMapper extends BaseMapper<LlmConfig> {

    @Select("SELECT * FROM t_llm_config WHERE user_id = #{userId}")
    LlmConfig findByUserId(@Param("userId") Long userId);
}
