package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.CreatorStatsService;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 创作者作品数据分析接口（前端通过 /api 代理访问）。
 */
@RestController
@RequestMapping("/creator/stats")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
public class CreatorStatsController {

    private final CreatorStatsService creatorStatsService;

    @GetMapping("/overview")
    public Result<CreatorStatsOverviewVO> overview() {
        return Result.success(creatorStatsService.overview());
    }

    @GetMapping("/song/{songId}/trend")
    public Result<SongPlayTrendVO> songTrend(@PathVariable Long songId,
                                             @RequestParam(defaultValue = "7") int days) {
        return Result.success(creatorStatsService.songTrend(songId, days));
    }
}
