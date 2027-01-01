package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.RoomService;
import com.example.firstspringboot.vo.RoomSnapshotVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/rooms")
public class RoomController {
    @Resource
    private RoomService roomService;

    @PostMapping
    public Result<RoomSnapshotVO> create() {
        return Result.success(roomService.create(user()));
    }

    @PostMapping("/{code}/join")
    public Result<RoomSnapshotVO> join(@PathVariable String code) {
        return Result.success(roomService.join(code, user()));
    }

    @GetMapping("/{code}")
    public Result<RoomSnapshotVO> snapshot(@PathVariable String code) {
        return Result.success(roomService.snapshot(code, user()));
    }

    @PostMapping("/{code}/ticket")
    public Result<Map<String, String>> ticket(@PathVariable String code) {
        return Result.success(Map.of("ticket", roomService.issueTicket(code, user())));
    }

    private static long user() {
        return LoginUserContext.requireLoginId("请先登录");
    }
}
