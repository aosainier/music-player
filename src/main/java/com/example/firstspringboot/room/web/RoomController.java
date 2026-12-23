package com.example.firstspringboot.room.web;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.room.RoomService;
import com.example.firstspringboot.room.RoomSnapshot;
import com.example.firstspringboot.security.LoginUserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/rooms")
@RequiredArgsConstructor
public class RoomController {
    private final RoomService rooms;
    private final RoomTickets tickets;
    private final RoomBroadcast broadcast;

    @PostMapping
    public Result<RoomSnapshot> create() {
        return Result.success(rooms.create(user()));
    }

    @PostMapping("/{code}/join")
    public Result<RoomSnapshot> join(@PathVariable String code) {
        RoomSnapshot snapshot = rooms.join(code, user());
        broadcast.publish(snapshot);
        return Result.success(snapshot);
    }

    @GetMapping("/{code}")
    public Result<RoomSnapshot> snapshot(@PathVariable String code) {
        return Result.success(rooms.snapshot(code, user()));
    }

    @PostMapping("/{code}/ticket")
    public Result<Map<String, String>> ticket(@PathVariable String code) {
        long userId = user();
        RoomSnapshot snapshot = rooms.snapshot(code, userId);
        return Result.success(Map.of("ticket", tickets.issue(snapshot.code(), userId)));
    }

    private static long user() {
        return LoginUserContext.requireLoginId("请先登录");
    }
}
