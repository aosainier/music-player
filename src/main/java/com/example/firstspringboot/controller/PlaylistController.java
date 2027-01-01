package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.service.PlaylistService;
import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import com.example.firstspringboot.vo.UserThemePlaylistDetailVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 系统歌单与用户主题歌单接口。 */
@RestController
public class PlaylistController {

    @Resource
    private PlaylistService playlistService;

    @GetMapping("/playlists")
    public Result<List<PlaylistVO>> list() {
        return Result.success(playlistService.list());
    }

    @GetMapping("/playlists/{id}")
    public Result<PlaylistDetailVO> detail(@PathVariable("id") Long id) {
        return Result.success(playlistService.detail(id));
    }

    @PostMapping("/user/theme-playlists")
    public Result<UserThemePlaylistDetailVO> createThemePlaylist(@Valid @RequestBody UserThemePlaylistCreateDTO request) {
        return Result.success(playlistService.createThemePlaylist(request));
    }

    @GetMapping("/user/theme-playlists")
    public Result<List<UserThemePlaylistVO>> listThemePlaylists() {
        return Result.success(playlistService.listThemePlaylists());
    }

    @GetMapping("/user/theme-playlists/{id}")
    public Result<UserThemePlaylistDetailVO> themePlaylistDetail(@PathVariable Long id) {
        return Result.success(playlistService.themePlaylistDetail(id));
    }
}
