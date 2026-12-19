package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.common.WebRequestContext;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongPlayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/play")
@RequiredArgsConstructor
public class PlayController {
    private final SongPlayService songPlayService;

    @PostMapping("/report")
    public Result<Void> report(@Valid @RequestBody PlayReportDTO report) {
        Long userId = LoginUserContext.getUserId();
        songPlayService.report(report, userId, userId == null ? WebRequestContext.clientIp() : null);
        return Result.success();
    }
}
