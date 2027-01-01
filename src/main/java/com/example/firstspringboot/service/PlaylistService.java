package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import com.example.firstspringboot.vo.UserThemePlaylistDetailVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;

import java.util.List;

/** 系统歌单查询与用户主题歌单管理。 */
public interface PlaylistService {

    List<PlaylistVO> list();

    PlaylistDetailVO detail(Long id);

    UserThemePlaylistDetailVO createThemePlaylist(UserThemePlaylistCreateDTO request);

    List<UserThemePlaylistVO> listThemePlaylists();

    UserThemePlaylistDetailVO themePlaylistDetail(Long id);
}
