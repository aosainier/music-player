package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.AdminLyricReviewService;
import com.example.firstspringboot.vo.LyricFailureCountVO;
import com.example.firstspringboot.vo.LyricJobStageVO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.annotation.Resource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/lyrics/scheduler")
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
public class AdminLyricSchedulerController {
    @Resource
    private AdminLyricReviewService adminLyricReviewService;

    @GetMapping("/jobs/{jobId}/stages")
    public Result<List<LyricJobStageVO>> jobStages(@PathVariable @Min(1) long jobId) {
        return Result.success(adminLyricReviewService.latestStages(jobId));
    }

    @GetMapping("/failures")
    public Result<List<LyricFailureCountVO>> failures(@RequestParam(defaultValue = "24") @Min(1) @Max(168) int hours) {
        return Result.success(adminLyricReviewService.countFailures(hours));
    }
}
