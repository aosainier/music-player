package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongRecommendationService;
import com.example.firstspringboot.vo.SongRecommendationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/recommendations")
@RequiredArgsConstructor
public class SongRecommendationController {
    private final SongRecommendationService recommendations;

    @GetMapping("/daily")
    public Result<List<SongRecommendationVO>> daily(@RequestParam(defaultValue = "12") int limit) {
        return Result.success(recommendations.daily(LoginUserContext.getUserId(), limit));
    }

    @GetMapping("/similar/{songId}")
    public Result<List<SongRecommendationVO>> similar(@PathVariable long songId,
                                                      @RequestParam(defaultValue = "hybrid") String strategy,
                                                      @RequestParam(defaultValue = "8") int limit) {
        return Result.success(recommendations.similar(songId, strategy, limit));
    }
}
