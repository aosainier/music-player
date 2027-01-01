package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.UserThemePlaylist;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface UserThemePlaylistMapper extends BaseMapper<UserThemePlaylist> {

    List<UserThemePlaylistVO> listOwned(@Param("userId") long userId);
}
