package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.SongRankService;
import com.example.firstspringboot.service.SongRankService.Type;
import com.example.firstspringboot.vo.SongRankVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/rank")
@RequiredArgsConstructor
public class SongRankController {
    private final SongRankService songRankService;

    @GetMapping("/list")
    public Result<List<SongRankVO>> list(@RequestParam(defaultValue = "day") String type,
                                        @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("榜单数量须在1至100之间");
        }
        Type rankType;
        try {
            rankType = Type.valueOf(type.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("榜单类型须为 day、week、month、new 或 surge");
        }
        return Result.success(songRankService.list(rankType, limit));
    }
}
