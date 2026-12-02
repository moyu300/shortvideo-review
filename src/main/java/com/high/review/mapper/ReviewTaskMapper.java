package com.high.review.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.high.review.entity.ReviewTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReviewTaskMapper extends BaseMapper<ReviewTask> {

    @Select("SELECT * FROM review_task WHERE video_id = #{videoId} AND task_type = #{taskType} " +
            "ORDER BY id DESC LIMIT 1")
    ReviewTask selectLatestByVideoIdAndType(@Param("videoId") Long videoId,
                                            @Param("taskType") String taskType);

    @Select("SELECT * FROM review_task WHERE video_id = #{videoId} ORDER BY id DESC LIMIT 1")
    ReviewTask selectLatestByVideoId(@Param("videoId") Long videoId);
}
