package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongPlayService;
import com.example.firstspringboot.utils.WebRequestUtil;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlayController {

    @Resource
    private SongPlayService songPlayService;

    @PostMapping("/play/progress")
    public Result<Void> progress(@Valid @RequestBody PlayReportDTO progress) {
        songPlayService.saveProgress(progress, LoginUserContext.requireLoginId("请先登录"));
        return Result.success();
    }

    @PostMapping("/play/report")
    public Result<Void> report(@Valid @RequestBody PlayReportDTO report) {
        Long userId = LoginUserContext.getUserId();
        songPlayService.report(report, userId, userId == null ? WebRequestUtil.clientIp() : null);
        return Result.success();
    }

    /** 兼容只上报播放开始的旧客户端。此接口不计入有效播放。 */
    @PostMapping("/songs/{id}/play")
    public Result<Void> legacyPlay(@PathVariable("id") Long id) {
        return Result.success();
    }
}
