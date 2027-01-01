package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.service.CreatorSongService;
import com.example.firstspringboot.vo.CreatorSongVO;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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
 * 创作者作品管理与播放统计接口。
 */
@RestController
@RequestMapping("/creator")
@PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
public class CreatorSongController {

    @Resource
    private CreatorSongService creatorSongService;

    @PostMapping("/songs")
    public Result<CreatorSongVO> createSong(@Valid @RequestBody CreatorSongCreateDTO request) {
        return Result.success(creatorSongService.createSong(request));
    }

    @GetMapping("/songs")
    public Result<PageVO<CreatorSongVO>> listMySongs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(creatorSongService.listMySongs(page, pageSize));
    }

    @PutMapping("/songs/{id}/status")
    public Result<CreatorSongVO> updatePublishStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreatorSongStatusDTO request) {
        return Result.success(creatorSongService.updatePublishStatus(id, request));
    }

    @PutMapping("/songs/{id}/resubmit")
    public Result<CreatorSongVO> resubmitSong(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreatorSongResubmitDTO request) {
        return Result.success(creatorSongService.resubmitSong(id, request));
    }

    @GetMapping("/stats/overview")
    public Result<CreatorStatsOverviewVO> overview() {
        return Result.success(creatorSongService.overview());
    }

    @GetMapping("/stats/song/{songId}/trend")
    public Result<SongPlayTrendVO> songTrend(
            @PathVariable Long songId,
            @RequestParam(defaultValue = "7") int days) {
        return Result.success(creatorSongService.songTrend(songId, days));
    }
}
