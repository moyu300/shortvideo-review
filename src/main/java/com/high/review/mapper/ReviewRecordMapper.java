package com.high.review.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.high.review.entity.ReviewRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReviewRecordMapper extends BaseMapper<ReviewRecord> {

    @Select("SELECT * FROM review_record WHERE video_id = #{videoId} AND review_type = #{reviewType} " +
            "ORDER BY id DESC LIMIT 1")
    ReviewRecord selectLatestByVideoIdAndType(@Param("videoId") Long videoId,
                                              @Param("reviewType") String reviewType);
}
