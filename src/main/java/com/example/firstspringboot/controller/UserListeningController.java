package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PlayHistoryPageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserListeningController {
    private final UserListeningService listeningService;

    @GetMapping("/play-history")
    public Result<PlayHistoryPageVO> history(@RequestParam(name = "page", defaultValue = "1") int page,
                                            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
                                            @RequestParam(name = "deduplicate", defaultValue = "false") boolean deduplicate) {
        return Result.success(listeningService.history(page, pageSize, deduplicate));
    }

    @GetMapping("/listening-report")
    public Result<ListeningReportVO> report() {
        return Result.success(listeningService.report());
    }
}
