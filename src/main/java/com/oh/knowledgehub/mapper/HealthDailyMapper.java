package com.oh.knowledgehub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oh.knowledgehub.entity.HealthDaily;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

@Mapper
public interface HealthDailyMapper extends BaseMapper<HealthDaily> {

    @Select("SELECT * FROM t_health_daily WHERE date = #{date} AND user_id = #{userId}")
    HealthDaily findByDate(Long userId, LocalDate date);

    @Select("SELECT AVG(resting_hr) FROM t_health_daily WHERE user_id = #{userId} AND resting_hr IS NOT NULL")
    Double calcBaselineRestingHr(Long userId);

    @Select("SELECT AVG(sleep_score) FROM t_health_daily WHERE user_id = #{userId} AND sleep_score IS NOT NULL")
    Double calcBaselineSleepScore(Long userId);

    @Select("SELECT COUNT(*) FROM t_health_daily WHERE user_id = #{userId} AND resting_hr IS NOT NULL")
    int countRecords(Long userId);
}
