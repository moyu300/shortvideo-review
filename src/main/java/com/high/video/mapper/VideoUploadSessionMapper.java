package com.high.video.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.high.video.entity.VideoUploadSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface VideoUploadSessionMapper extends BaseMapper<VideoUploadSession> {

    @Select("SELECT * FROM video_upload_session WHERE upload_id = #{uploadId} LIMIT 1")
    VideoUploadSession selectByUploadId(@Param("uploadId") String uploadId);

    @Select("SELECT * FROM video_upload_session WHERE upload_id = #{uploadId} FOR UPDATE")
    VideoUploadSession selectByUploadIdForUpdate(@Param("uploadId") String uploadId);
}
