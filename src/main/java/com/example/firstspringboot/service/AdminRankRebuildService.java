package com.example.firstspringboot.service;

import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.AdminRankRebuildMapper;
import com.example.firstspringboot.mapper.AdminRankRebuildMapper.RebuildResult;
import com.example.firstspringboot.vo.AdminRankRebuildVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminRankRebuildService {

    private final ObjectProvider<SongRankMaintenance> maintenanceProvider;
    private final AdminRankRebuildMapper rebuildMapper;
    private final RedisTemplate<String, String> redisTemplate;

    public AdminRankRebuildVO getStatus(LocalDate day) {
        LocalDate target = day != null ? day : LocalDate.now(SongPlayRecorded.ZONE).minusDays(1);
        validateDate(target);
        return toResult(target, rebuildMapper.find(target));
    }

    public AdminRankRebuildVO rebuild(LocalDate day) {
        validateDate(day);
        SongRankMaintenance maintenance = maintenanceProvider.getIfAvailable();
        if (maintenance == null) {
            throw new BusinessException("榜单维护功能当前未启用");
        }
        String status;
        try {
            status = maintenance.restoreClosedDay(day).name();
        } catch (DataAccessException e) {
            log.warn("管理员恢复 {} 日榜失败", day, e);
            status = "FAILED";
        }
        long completed = Instant.now().toEpochMilli();
        Long lastUpdate = "SUCCESS".equals(status) ? completed : null;
        RebuildResult result = new RebuildResult(lastUpdate, completed, status);
        rebuildMapper.record(day, result);
        return toResult(day, rebuildMapper.find(day));
    }

    private AdminRankRebuildVO toResult(LocalDate day, RebuildResult result) {
        Instant updatedAt = lastRedisUpdate(day);
        if (updatedAt == null && result != null && result.updatedAt() != null && result.updatedAt() > 0) {
            updatedAt = Instant.ofEpochMilli(result.updatedAt());
        }
        String status = result == null ? "NEVER_RUN" : result.status();
        String message = switch (status) {
            case "SUCCESS" -> "日榜已恢复";
            case "EMPTY" -> "该日期没有有效播放统计";
            case "ALREADY_PRESENT" -> "该日期的日榜已存在";
            case "FAILED" -> "恢复失败，请检查数据库和 Redis 后重试";
            default -> "该日期暂无手工恢复记录";
        };
        return new AdminRankRebuildVO(day, updatedAt,
                result == null ? null : Instant.ofEpochMilli(result.attemptedAt()), status, message);
    }

    private Instant lastRedisUpdate(LocalDate day) {
        try {
            String seconds = redisTemplate.opsForValue().get(SongRankService.key(SongRankService.Type.DAY, day)
                    + ":updated-at");
            return seconds == null ? null : Instant.ofEpochSecond(Long.parseLong(seconds));
        } catch (DataAccessException | NumberFormatException e) {
            return null;
        }
    }

    private static void validateDate(LocalDate day) {
        if (day == null || day.getYear() < 1000 || day.getYear() > 9999) {
            throw new IllegalArgumentException("日期无效");
        }
    }
}
