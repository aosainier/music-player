package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.AdminRankRebuildService;
import com.example.firstspringboot.vo.AdminRankRebuildVO;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/admin/rank/rebuild")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRankRebuildController {

    @Resource
    private AdminRankRebuildService adminRankRebuildService;

    @GetMapping
    public Result<AdminRankRebuildVO> status(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success(adminRankRebuildService.getStatus(date));
    }

    @PostMapping
    public Result<AdminRankRebuildVO> rebuild(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success(adminRankRebuildService.rebuild(date));
    }
}
