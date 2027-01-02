package com.example.firstspringboot.common;

import com.example.firstspringboot.dto.RoomAccessDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class RoomTicketsTest {

    private static final String TICKET = "018c3f2e-7a1b-7c4d-9e2f-1a2b3c4d5e6f";
    private static final String KEY = "listen:ticket:" + TICKET;

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final RoomTickets tickets = new RoomTickets();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(tickets, "stringRedisTemplate", redis);
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void issueStoresRoomCodeAndUserIdWithThirtySecondTtl() {
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);

        String ticket = tickets.issue("ABCD2345", 42L);

        assertThat(ticket).matches("[0-9a-f-]{36}");
        verify(values).set(key.capture(), eq("ABCD2345:42"), eq(Duration.ofSeconds(30)));
        assertThat(key.getValue()).isEqualTo("listen:ticket:" + ticket);
    }

    @Test
    void consumeRejectsMalformedTicketWithoutTouchingRedis() {
        assertThat(tickets.consume(null)).isNull();
        assertThat(tickets.consume("short")).isNull();
        assertThat(tickets.consume("018c3f2e_7a1b_7c4d_9e2f_1a2b3c4d5e6f")).isNull();
        verifyNoInteractions(values);
    }

    @Test
    void consumeReturnsNullWhenTicketMissingInRedis() {
        when(values.getAndDelete(KEY)).thenReturn(null);

        assertThat(tickets.consume(TICKET)).isNull();
        verify(values).getAndDelete(KEY);
    }

    @Test
    void consumeParsesValidTicketValue() {
        when(values.getAndDelete(KEY)).thenReturn("ABCD2345:42");

        RoomAccessDTO access = tickets.consume(TICKET);

        assertThat(access).isNotNull();
        assertThat(access.getCode()).isEqualTo("ABCD2345");
        assertThat(access.getUserId()).isEqualTo(42L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROOM1234:42",                    // 房间码含非法字符（且包含被排除的数字 1）
            " ABCD2345:42",                   // 房间码含空白字符
            "",                               // 空白内容
            ":",                              // 房间码与用户 ID 均为空
            ":42",                            // 房间码为空
            "ABCD2345:",                      // 用户 ID 为空
            "ABCD2345",                       // 无分隔符
            "ABCD2345:abc",                   // 用户 ID 非数字
            "ABCD2345:99999999999999999999"   // 用户 ID 超出 long 范围
    })
    void consumeReturnsNullForAbnormalTicketValuesAndStillConsumesThem(String value) {
        when(values.getAndDelete(KEY)).thenReturn(value);

        assertThat(tickets.consume(TICKET)).isNull();
        // 每个异常内容同样被 getAndDelete 原子消费一次，不会留在 Redis 中被重复使用。
        verify(values).getAndDelete(KEY);
    }
}
