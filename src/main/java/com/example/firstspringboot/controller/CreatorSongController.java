package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.service.CreatorSongService;
import com.example.firstspringboot.vo.CreatorSongPageVO;
import com.example.firstspringboot.vo.CreatorSongVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 创作者音乐作品管理接口（前端经 /api 代理访问 /api/creator/songs）。
 */
@RestController
@RequestMapping("/creator/songs")
@PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
@RequiredArgsConstructor
public class CreatorSongController {

    private final CreatorSongService creatorSongService;

    @PostMapping
    public Result<CreatorSongVO> createSong(@Valid @RequestBody CreatorSongCreateDTO request) {
        return Result.success(creatorSongService.createSong(request));
    }

    @GetMapping
    public Result<CreatorSongPageVO> listMySongs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(creatorSongService.listMySongs(page, pageSize));
    }

    @PutMapping("/{id}/status")
    public Result<CreatorSongVO> updatePublishStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreatorSongStatusDTO request) {
        return Result.success(creatorSongService.updatePublishStatus(id, request));
    }

    @PutMapping("/{id}/resubmit")
    public Result<CreatorSongVO> resubmitSong(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreatorSongResubmitDTO request) {
        return Result.success(creatorSongService.resubmitSong(id, request));
    }
}
