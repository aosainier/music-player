package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.AdminReportHandleDTO;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.service.ContentReportService;
import com.example.firstspringboot.vo.AdminReportVO;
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
 * 管理员举报列表与处理接口（前端经 /api 代理访问 /api/admin/reports/**）。
 */
@RestController
@RequestMapping("/admin/reports")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReportController {

    @Resource
    private ContentReportService contentReportService;

    @GetMapping
    public Result<PageVO<AdminReportVO>> list(
            @RequestParam(required = false) ContentReportStatus status,
            @RequestParam(required = false) ContentReportTargetType targetType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(contentReportService.listReports(status, targetType, page, pageSize));
    }

    @PostMapping("/{id}/handle")
    public Result<AdminReportVO> handle(
            @PathVariable("id") Long id,
            @Valid @RequestBody AdminReportHandleDTO request) {
        return Result.success(contentReportService.handleReport(id, request));
    }
}
