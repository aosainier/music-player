package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.SongLike;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SongLikeMapper extends BaseMapper<SongLike> {

}
