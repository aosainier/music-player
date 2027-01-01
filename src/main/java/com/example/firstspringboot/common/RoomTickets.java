package com.example.firstspringboot.common;

import com.example.firstspringboot.dto.RoomAccessDTO;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
public class RoomTickets {
    private static final String PREFIX = "listen:ticket:";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public String issue(String roomCode, long userId) {
        String ticket = UUID.randomUUID().toString();
        stringRedisTemplate.opsForValue().set(PREFIX + ticket, roomCode + ":" + userId, Duration.ofSeconds(30));
        return ticket;
    }

    public RoomAccessDTO consume(String ticket) {
        if (ticket == null || !ticket.matches("[0-9a-f-]{36}")) {
            return null;
        }
        String value = stringRedisTemplate.opsForValue().getAndDelete(PREFIX + ticket);
        if (value == null) {
            return null;
        }
        int separator = value.indexOf(':');
        return new RoomAccessDTO(value.substring(0, separator), Long.parseLong(value.substring(separator + 1)));
    }
}
