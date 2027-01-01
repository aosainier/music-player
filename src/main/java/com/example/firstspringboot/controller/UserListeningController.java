package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.AnnualListeningStatsVO;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO;
import com.example.firstspringboot.vo.AnnualReportVO;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user")
public class UserListeningController {

    @Resource
    private UserListeningService userListeningService;

    @GetMapping("/play-history")
    public Result<PageVO<PlayHistoryItemVO>> history(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @RequestParam(name = "deduplicate", defaultValue = "false") boolean deduplicate) {
        return Result.success(userListeningService.history(page, pageSize, deduplicate));
    }

    @GetMapping("/listening-report")
    public Result<ListeningReportVO> report() {
        return Result.success(userListeningService.report());
    }

    @GetMapping("/listening-stats")
    public Result<AnnualListeningStatsVO> statistics(@RequestParam("year") int year) {
        return Result.success(userListeningService.statistics(year));
    }

    @GetMapping("/annual-report")
    public Result<AnnualReportVO> annualReport(@RequestParam("year") int year) {
        return annualReportView(userListeningService.annualReport(year, false));
    }

    @PostMapping("/annual-report/rebuild")
    public Result<AnnualReportVO> rebuildAnnualReport(@RequestParam("year") int year) {
        return annualReportView(userListeningService.annualReport(year, true));
    }

    // 快照事务提交后再润色，模型请求不占用数据库连接和行锁。
    private Result<AnnualReportVO> annualReportView(AnnualReportSnapshotVO report) {
        return Result.success(new AnnualReportVO(report, userListeningService.describe(report.getStats())));
    }
}
