package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.mapper.LyricJobStageMapper;
import com.example.firstspringboot.mapper.LyricJobStageMapper.FailureCount;
import com.example.firstspringboot.mapper.LyricJobStageMapper.StageEntry;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
public class AdminLyricSchedulerController {
    private final LyricJobStageMapper stages;

    @GetMapping("/jobs/{jobId}/stages")
    public Result<List<StageEntry>> jobStages(@PathVariable @Min(1) long jobId) {
        return Result.success(stages.latestStages(jobId));
    }

    @GetMapping("/failures")
    public Result<List<FailureCount>> failures(@RequestParam(defaultValue = "24") @Min(1) @Max(168) int hours) {
        return Result.success(stages.countFailures(hours));
    }
}
