package com.example.firstspringboot.room.web;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RoomTickets {
    private static final String PREFIX = "listen:ticket:";
    private final StringRedisTemplate redis;

    public String issue(String roomCode, long userId) {
        String ticket = UUID.randomUUID().toString();
        redis.opsForValue().set(PREFIX + ticket, roomCode + ":" + userId, Duration.ofSeconds(30));
        return ticket;
    }

    public Access consume(String ticket) {
        if (ticket == null || !ticket.matches("[0-9a-f-]{36}")) return null;
        String value = redis.opsForValue().getAndDelete(PREFIX + ticket);
        if (value == null) return null;
        int separator = value.indexOf(':');
        return new Access(value.substring(0, separator), Long.parseLong(value.substring(separator + 1)));
    }

    public record Access(String code, long userId) {
    }
}
