package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.AiSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface AiSessionMapper extends BaseMapper<AiSession> {

    @Update("UPDATE t_ai_session SET last_active_at = #{now} WHERE id = #{id}")
    int touchLastActive(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE t_ai_session SET total_tokens = total_tokens + #{tokens} WHERE id = #{id}")
    int incrementTokens(@Param("id") Long id, @Param("tokens") Long tokens);
}
