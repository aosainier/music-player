package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.SongLike;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SongLikeMapper extends BaseMapper<SongLike> {

    @Select("SELECT COUNT(*) FROM song_like sl INNER JOIN song s ON sl.song_id = s.id WHERE s.creator_id = #{creatorId}")
    long countByCreatorId(@Param("creatorId") Long creatorId);

    @Select("SELECT COUNT(*) FROM song_like WHERE song_id = #{songId}")
    long countBySongId(@Param("songId") Long songId);
}
