package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.ContentReportCreateDTO;
import com.example.firstspringboot.service.ContentReportService;
import com.example.firstspringboot.vo.ContentReportVO;
import com.example.firstspringboot.vo.MyReportPageVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 普通用户举报提交接口（前端经 /api 代理访问 /api/report）。
 */
@RestController
@RequestMapping("/report")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class ReportController {

    private final ContentReportService contentReportService;

    @PostMapping
    public Result<ContentReportVO> submit(@Valid @RequestBody ContentReportCreateDTO request) {
        return Result.success(contentReportService.submitReport(request));
    }

    @GetMapping("/mine")
    public Result<MyReportPageVO> mine(@RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(contentReportService.listMyReports(page, pageSize));
    }
}
