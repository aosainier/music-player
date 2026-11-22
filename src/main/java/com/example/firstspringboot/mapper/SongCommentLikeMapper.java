package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 联合主键表不使用 BaseMapper 的单主键方法。 */
@Mapper
public interface SongCommentLikeMapper {
    int insertIfAbsent(@Param("commentId") Long commentId, @Param("userId") Long userId);
    int deleteLike(@Param("commentId") Long commentId, @Param("userId") Long userId);
}
