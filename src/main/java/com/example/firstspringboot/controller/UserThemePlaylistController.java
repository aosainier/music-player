package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.service.UserThemePlaylistService;
import com.example.firstspringboot.vo.UserThemePlaylistDetailVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/user/theme-playlists")
@RequiredArgsConstructor
public class UserThemePlaylistController {
    private final UserThemePlaylistService service;

    @PostMapping
    public Result<UserThemePlaylistDetailVO> save(@Valid @RequestBody UserThemePlaylistCreateDTO request) {
        return Result.success(service.create(request));
    }

    @GetMapping
    public Result<List<UserThemePlaylistVO>> list() {
        return Result.success(service.list());
    }

    @GetMapping("/{id}")
    public Result<UserThemePlaylistDetailVO> detail(@PathVariable Long id) {
        return Result.success(service.detail(id));
    }
}
