package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.MemoryFact;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MemoryFactMapper extends BaseMapper<MemoryFact> {

    @Select("<script>" +
            "SELECT DISTINCT m.* FROM t_memory_fact m WHERE m.user_id = #{userId} " +
            "AND (" +
            "<foreach collection='tags' item='t' separator=' OR '>" +
            "FIND_IN_SET(#{t}, m.tags) > 0" +
            "</foreach>" +
            ") ORDER BY m.pinned DESC, m.updated_at DESC LIMIT 10" +
            "</script>")
    List<MemoryFact> findByAnyTag(@Param("userId") Long userId,
                                  @Param("tags") List<String> tags);

    @Select("SELECT * FROM t_memory_fact WHERE user_id = #{userId} " +
            "AND fact LIKE CONCAT('%', #{keyword}, '%') ORDER BY pinned DESC, updated_at DESC LIMIT 10")
    List<MemoryFact> searchByKeyword(@Param("userId") Long userId,
                                     @Param("keyword") String keyword);

    @Select("SELECT * FROM t_memory_fact WHERE user_id = #{userId} " +
            "AND pinned = 1 ORDER BY updated_at DESC LIMIT 5")
    List<MemoryFact> findPinned(@Param("userId") Long userId);
}
