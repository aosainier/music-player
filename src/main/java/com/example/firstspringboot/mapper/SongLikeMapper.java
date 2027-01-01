package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.SongLike;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SongLikeMapper extends BaseMapper<SongLike> {

    long countByCreatorId(@Param("creatorId") Long creatorId);

    long countBySongId(@Param("songId") Long songId);

    List<Long> selectRecentLikes(@Param("userId") long userId);
}
