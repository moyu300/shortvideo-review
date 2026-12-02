package com.high.stats.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.high.stats.entity.StatDaily;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface StatDailyMapper extends BaseMapper<StatDaily> {

    @Insert("INSERT INTO stat_daily(stat_date, category_id, upload_count, pass_count, reject_count) " +
            "VALUES(#{statDate}, #{categoryId}, #{uploadCount}, #{passCount}, #{rejectCount}) " +
            "ON DUPLICATE KEY UPDATE " +
            "upload_count = VALUES(upload_count), " +
            "pass_count = VALUES(pass_count), " +
            "reject_count = VALUES(reject_count)")
    int upsert(StatDaily stat);
}
