package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.ThemeSearchDTO;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongRecommendationService;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.ThemeSearchVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/recommendations")
public class SongRecommendationController {

    @Resource
    private SongRecommendationService songRecommendationService;

    @GetMapping("/daily")
    public Result<List<SongRecommendationVO>> daily(@RequestParam(defaultValue = "12") int limit) {
        return Result.success(songRecommendationService.daily(LoginUserContext.getUserId(), limit));
    }

    @GetMapping("/similar/{songId}")
    public Result<List<SongRecommendationVO>> similar(@PathVariable long songId,
                                                      @RequestParam(defaultValue = "hybrid") String strategy,
                                                      @RequestParam(defaultValue = "8") int limit) {
        return Result.success(songRecommendationService.similar(songId, strategy, limit));
    }

    @PostMapping("/theme")
    public Result<ThemeSearchVO> searchTheme(@Valid @RequestBody ThemeSearchDTO request) {
        int limit = request.getLimit() == null ? 12 : request.getLimit();
        return Result.success(songRecommendationService.searchTheme(request.getQuery(), limit));
    }
}
