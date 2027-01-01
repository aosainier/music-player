package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.SongRankMaintenance;
import com.example.firstspringboot.service.AdminRankRebuildService;
import com.example.firstspringboot.mapper.AdminRankRebuildMapper;
import com.example.firstspringboot.dto.RankRebuildResultDTO;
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
            RankRebuildResultDTO result = args.getArgument(1);
            assertThat(result.getUpdatedAt()).isNull();
            assertThat(result.getStatus()).isEqualTo("FAILED");
            return null;
        }).when(mapper).record(eq(DAY), any(RankRebuildResultDTO.class));
        when(mapper.find(DAY)).thenReturn(new RankRebuildResultDTO(123000L, 456000L, "FAILED"));

        var status = service().rebuild(DAY);

        assertThat(status.getUpdatedAt()).isEqualTo(Instant.ofEpochSecond(123));
        assertThat(status.getAttemptedAt()).isEqualTo(Instant.ofEpochSecond(456));
        assertThat(status.getStatus()).isEqualTo("FAILED");
    }

    @Test
    void reportsExistingRedisUpdateWithoutInventingAnAttempt() {
        when(redis.opsForValue()).thenReturn(redisValues);
        when(redisValues.get("rank:song:day:20240131:updated-at")).thenReturn("123");
        var status = service().getStatus(DAY);

        assertThat(status.getUpdatedAt()).isEqualTo(Instant.ofEpochSecond(123));
        assertThat(status.getAttemptedAt()).isNull();
        assertThat(status.getStatus()).isEqualTo("NEVER_RUN");
    }

    private AdminRankRebuildService service() {
        return new AdminRankRebuildServiceImpl(maintenanceProvider, mapper, redis);
    }
}
