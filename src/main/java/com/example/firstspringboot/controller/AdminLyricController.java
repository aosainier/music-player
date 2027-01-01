package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.AdminLyricApproveDTO;
import com.example.firstspringboot.service.AdminLyricReviewService;
import com.example.firstspringboot.vo.AdminFailedLyricVO;
import com.example.firstspringboot.vo.AdminLyricReviewVO;
import com.example.firstspringboot.vo.LyricVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员异常歌词人工复核接口（前端经 /api 代理访问 /api/admin/lyrics/**）。
 */
@RestController
@RequestMapping("/admin/lyrics")
@PreAuthorize("hasRole('ADMIN')")
public class AdminLyricController {

    @Resource
    private AdminLyricReviewService adminLyricReviewService;

    @GetMapping("/review-queue")
    public Result<PageVO<AdminLyricReviewVO>> reviewQueue(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(adminLyricReviewService.listReviewQueue(page, pageSize));
    }

    @GetMapping("/failed-queue")
    public Result<PageVO<AdminFailedLyricVO>> failedQueue(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(adminLyricReviewService.listFailedQueue(page, pageSize));
    }

    @PostMapping("/failed/{jobId}/retry")
    public Result<Void> retry(@PathVariable Long jobId) {
        adminLyricReviewService.retryFailedJob(jobId);
        return Result.success();
    }

    @PostMapping("/failed/{jobId}/manual")
    public Result<Void> transferToReview(@PathVariable Long jobId) {
        adminLyricReviewService.transferFailedJob(jobId);
        return Result.success();
    }

    @PostMapping("/{songId}/approve")
    public Result<LyricVO> approve(
            @PathVariable("songId") Long songId,
            @RequestBody(required = false) @Valid AdminLyricApproveDTO request) {
        return Result.success(adminLyricReviewService.approve(songId, request));
    }
}
