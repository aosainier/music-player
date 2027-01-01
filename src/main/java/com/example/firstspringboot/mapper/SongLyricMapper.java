package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.dto.LyricExcerptDTO;
import com.example.firstspringboot.entity.SongLyric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface SongLyricMapper extends BaseMapper<SongLyric> {

    List<LyricExcerptDTO> selectManualLyricExcerpts(@Param("songIds") Collection<Long> songIds);
}
