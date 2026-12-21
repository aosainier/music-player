package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.AdminRankRebuildMapper;
import com.example.firstspringboot.mapper.AdminRankRebuildMapper.RebuildResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminRankRebuildServiceTest {

    private static final LocalDate DAY = LocalDate.of(2024, 1, 31);

    @Mock
    private ObjectProvider<SongRankMaintenance> maintenanceProvider;
    @Mock
    private SongRankMaintenance maintenance;
    @Mock
    private AdminRankRebuildMapper mapper;
    @Mock
    private RedisTemplate<String, String> redis;
    @Mock
    private ValueOperations<String, String> redisValues;

    @Test
    void persistsFailureWithoutReplacingTheLastSuccessfulUpdate() {
        when(maintenanceProvider.getIfAvailable()).thenReturn(maintenance);
        when(maintenance.restoreClosedDay(DAY)).thenThrow(new RedisConnectionFailureException("offline"));
        when(redis.opsForValue()).thenReturn(redisValues);
        when(redisValues.get("rank:song:day:20240131:updated-at"))
                .thenThrow(new RedisConnectionFailureException("offline"));
        doAnswer(args -> {
            RebuildResult result = args.getArgument(1);
            assertThat(result.updatedAt()).isNull();
            assertThat(result.status()).isEqualTo("FAILED");
            return null;
        }).when(mapper).record(eq(DAY), any(RebuildResult.class));
        when(mapper.find(DAY)).thenReturn(new RebuildResult(123000L, 456000L, "FAILED"));

        var status = service().rebuild(DAY);

        assertThat(status.updatedAt()).isEqualTo(Instant.ofEpochSecond(123));
        assertThat(status.attemptedAt()).isEqualTo(Instant.ofEpochSecond(456));
        assertThat(status.status()).isEqualTo("FAILED");
    }

    @Test
    void reportsExistingRedisUpdateWithoutInventingAnAttempt() {
        when(redis.opsForValue()).thenReturn(redisValues);
        when(redisValues.get("rank:song:day:20240131:updated-at")).thenReturn("123");
        var status = service().getStatus(DAY);

        assertThat(status.updatedAt()).isEqualTo(Instant.ofEpochSecond(123));
        assertThat(status.attemptedAt()).isNull();
        assertThat(status.status()).isEqualTo("NEVER_RUN");
    }

    private AdminRankRebuildService service() {
        return new AdminRankRebuildService(maintenanceProvider, mapper, redis);
    }
}
