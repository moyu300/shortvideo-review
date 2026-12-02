package com.high.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.high.auth.entity.UserToken;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserTokenMapper extends BaseMapper<UserToken> {

    @Select("SELECT * FROM user_token WHERE user_id = #{userId} LIMIT 1")
    UserToken selectByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM user_token WHERE access_token = #{token} LIMIT 1")
    UserToken selectByAccessToken(@Param("token") String token);

    @Select("SELECT * FROM user_token WHERE refresh_token = #{token} LIMIT 1")
    UserToken selectByRefreshToken(@Param("token") String token);

    @Delete("DELETE FROM user_token WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);
}
