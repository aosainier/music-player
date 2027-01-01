package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.RankRebuildResultDTO;
import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.event.SongPlayRecorded;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.AdminRankRebuildMapper;
import com.example.firstspringboot.service.AdminRankRebuildService;
import com.example.firstspringboot.service.SongRankMaintenance;
import com.example.firstspringboot.vo.AdminRankRebuildVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;

@Service("adminRankRebuildService")
@NoArgsConstructor
@AllArgsConstructor
@Slf4j
public class AdminRankRebuildServiceImpl implements AdminRankRebuildService {

    @Autowired
    private ObjectProvider<SongRankMaintenance> songRankMaintenanceProvider;

    @Resource
    private AdminRankRebuildMapper adminRankRebuildMapper;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Override
    public AdminRankRebuildVO getStatus(LocalDate day) {
        LocalDate target = day != null ? day : LocalDate.now(SongPlayRecorded.ZONE).minusDays(1);
        validateDate(target);
        return toResult(target, adminRankRebuildMapper.find(target));
    }

    @Override
    public AdminRankRebuildVO rebuild(LocalDate day) {
        validateDate(day);
        SongRankMaintenance maintenance = songRankMaintenanceProvider.getIfAvailable();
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
        RankRebuildResultDTO result = new RankRebuildResultDTO(lastUpdate, completed, status);
        adminRankRebuildMapper.record(day, result);
        return toResult(day, adminRankRebuildMapper.find(day));
    }

    private AdminRankRebuildVO toResult(LocalDate day, RankRebuildResultDTO result) {
        Instant updatedAt = lastRedisUpdate(day);
        if (updatedAt == null && result != null && result.getUpdatedAt() != null && result.getUpdatedAt() > 0) {
            updatedAt = Instant.ofEpochMilli(result.getUpdatedAt());
        }
        String status = result == null ? "NEVER_RUN" : result.getStatus();
        String message = switch (status) {
            case "SUCCESS" -> "日榜已恢复";
            case "EMPTY" -> "该日期没有有效播放统计";
            case "ALREADY_PRESENT" -> "该日期的日榜已存在";
            case "FAILED" -> "恢复失败，请检查数据库和 Redis 后重试";
            default -> "该日期暂无手工恢复记录";
        };
        return new AdminRankRebuildVO(day, updatedAt,
                result == null ? null : Instant.ofEpochMilli(result.getAttemptedAt()), status, message);
    }

    private Instant lastRedisUpdate(LocalDate day) {
        try {
            String seconds = redisTemplate.opsForValue().get(SongRankType.DAY.key(day)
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
