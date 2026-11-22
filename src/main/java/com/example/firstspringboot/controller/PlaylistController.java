package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.PlaylistService;
import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/** 系统歌单接口，匿名可访问。 */
@RestController
@RequestMapping("/playlists")
public class PlaylistController {
    @Resource
    private PlaylistService playlistService;

    @GetMapping
    public Result<List<PlaylistVO>> list() {
        return Result.success(playlistService.list());
    }

    @GetMapping("/{id}")
    public Result<PlaylistDetailVO> detail(@PathVariable("id") Long id) {
        return Result.success(playlistService.detail(id));
    }
}
