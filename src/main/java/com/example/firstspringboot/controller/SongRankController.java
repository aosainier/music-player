package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.service.SongRankService;
import com.example.firstspringboot.vo.SongRankVO;
import com.example.firstspringboot.vo.SongVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

@RestController
public class SongRankController {

    @Resource
    private SongRankService songRankService;

    @GetMapping("/rank/list")
    public Result<List<SongRankVO>> list(@RequestParam(defaultValue = "day") String type,
                                        @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("榜单数量须在1至100之间");
        }
        SongRankType rankType;
        try {
            rankType = SongRankType.valueOf(type.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("榜单类型须为 day、week、month、new 或 surge");
        }
        return Result.success(songRankService.list(rankType, limit));
    }

    @GetMapping("/songs/ranking")
    public Result<List<SongVO>> ranking() {
        return Result.success(songRankService.ranking());
    }
}
