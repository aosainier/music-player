package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.AnnualReport;
import com.example.firstspringboot.vo.AnnualReport.Mode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class AnnualReportService {
    // 统计口径或快照格式发生不兼容变化时递增，旧版本仍可保留。
    private static final int VERSION = 2;
    private final AnnualListeningService listening;
    private final AnnualReportMapper reports;
    private final ObjectMapper json;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AnnualReport report(int year, boolean rebuild) {
        long userId = LoginUserContext.requireLoginId("请先登录");
        LocalDateTime now = now();
        AnnualListeningService.validateYear(year, now.getYear());
        if (year == now.getYear()) return generate(year, Mode.PREVIEW, now);

        if (!rebuild) {
            AnnualReport cached = read(reports.find(userId, year, VERSION), year, now);
            if (cached != null) return cached;
        }
        // 首次生成也要有可锁定的行。等待并发生成完成后复查，失败时占位和更新一起回滚。
        reports.ensureRow(userId, year, VERSION);
        String previous = reports.lock(userId, year, VERSION);
        now = now();
        if (!rebuild) {
            AnnualReport cached = read(previous, year, now);
            if (cached != null) return cached;
        }
        AnnualReport result = generate(year, Mode.SNAPSHOT, now);
        try {
            reports.save(userId, year, VERSION, json.writeValueAsString(result));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("年度报告保存失败", e);
        }
        return result;
    }

    private AnnualReport generate(int year, Mode mode, LocalDateTime now) {
        var stats = listening.statistics(year);
        boolean empty = stats.totalDurationSeconds() == 0 && stats.totalPlayCount() == 0;
        return new AnnualReport(year, VERSION, mode, now, empty, stats);
    }

    private AnnualReport read(String payload, int year, LocalDateTime now) {
        if (payload == null) return null;
        try {
            AnnualReport report = json.readerFor(AnnualReport.class)
                    .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES).readValue(payload);
            if (report == null || report.mode() != Mode.SNAPSHOT || report.version() != VERSION
                    || report.year() != year || report.stats() == null || report.stats().year() != year
                    || report.generatedAt() == null || expired(year, report.generatedAt(), now)) return null;
            return report;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    // 跨年后还有 8 天允许补报。期间按需每小时刷新，窗口关闭后再生成一次。
    static boolean expired(int year, LocalDateTime generated, LocalDateTime now) {
        LocalDateTime cutoff = LocalDateTime.of(year + 1, 1, 1, 0, 0).plusDays(8);
        return generated.isBefore(cutoff) && (!now.isBefore(cutoff) || !now.isBefore(generated.plusHours(1)));
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(SongPlayRecorded.ZONE).truncatedTo(ChronoUnit.MILLIS);
    }
}
