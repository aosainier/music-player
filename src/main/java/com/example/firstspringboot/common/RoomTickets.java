package com.example.firstspringboot.common;

import com.example.firstspringboot.dto.RoomAccessDTO;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * 一起听歌房间入场票据：签发一次性短时效票据供 WebSocket 握手换取房间访问权。
 * 消费通过 getAndDelete 原子完成，票据无论内容是否合法都只会被使用一次。
 */
@Component
public class RoomTickets {

    /** 票据在 Redis 中的 Key 前缀 */
    private static final String PREFIX = "listen:ticket:";

    /** 票据有效期 */
    private static final Duration TICKET_TTL = Duration.ofSeconds(30);

    /** 房间码格式，与 RoomServiceImpl 的邀请码字符集 [A-HJ-NP-Z2-9]{8} 保持一致 */
    private static final String ROOM_CODE_FORMAT = "[A-HJ-NP-Z2-9]{8}";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /** 为房间成员签发一次性票据，值为 roomCode:userId。 */
    public String issue(String roomCode, long userId) {
        String ticket = UUID.randomUUID().toString();
        stringRedisTemplate.opsForValue().set(PREFIX + ticket, roomCode + ":" + userId, TICKET_TTL);
        return ticket;
    }

    /**
     * 原子消费票据并换取房间访问信息。
     *
     * <p>票据格式非法或 Redis 中不存在时返回 null；Redis 中存有异常格式的内容
     * （房间码不符合规则、用户 ID 为空、非数字或超出 long 范围）时同样按 null 处理，
     * 但该内容已被 getAndDelete 消费，不会重复使用。Redis 连接异常原样抛出，不做吞并。
     */
    public RoomAccessDTO consume(String ticket) {
        if (ticket == null || !ticket.matches("[0-9a-f-]{36}")) {
            return null;
        }
        String value = stringRedisTemplate.opsForValue().getAndDelete(PREFIX + ticket);
        if (value == null) {
            return null;
        }
        int separator = value.indexOf(':');
        if (separator <= 0 || separator == value.length() - 1) {
            return null;
        }
        String roomCode = value.substring(0, separator);
        if (!roomCode.matches(ROOM_CODE_FORMAT)) {
            return null;
        }
        try {
            return new RoomAccessDTO(roomCode, Long.parseLong(value.substring(separator + 1)));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
