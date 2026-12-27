package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.AnnualListeningService;
import com.example.firstspringboot.service.AnnualReportService;
import com.example.firstspringboot.service.AnnualPortraitService;
import com.example.firstspringboot.vo.AnnualPortrait;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.example.firstspringboot.vo.AnnualListeningStats;
import com.example.firstspringboot.vo.AnnualReport;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AnnualListeningController {
    private final AnnualListeningService service;
    private final AnnualReportService reports;
    private final AnnualPortraitService portraits;

    public record ReportView(@JsonUnwrapped AnnualReport report, AnnualPortrait portrait) {}

    @GetMapping("/user/annual-report")
    public Result<ReportView> report(@RequestParam("year") int year) {
        return view(reports.report(year, false));
    }

    @PostMapping("/user/annual-report/rebuild")
    public Result<ReportView> rebuild(@RequestParam("year") int year) {
        return view(reports.report(year, true));
    }

    // 快照事务提交后再润色，模型请求不占用数据库连接和行锁。
    private Result<ReportView> view(AnnualReport report) {
        return Result.success(new ReportView(report, portraits.describe(report.stats())));
    }

    @GetMapping("/user/listening-stats")
    public Result<AnnualListeningStats> statistics(@RequestParam("year") int year) {
        return Result.success(service.statistics(year));
    }
}
