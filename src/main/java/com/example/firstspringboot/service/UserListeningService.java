package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;
import com.example.firstspringboot.vo.PlayHistoryPageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserListeningService {
    private final SongPlayEventMapper eventMapper;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PlayHistoryPageVO history(int page, int pageSize, boolean deduplicate) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("页码须大于等于1，每页条数须在1至100之间");
        }

        long total = eventMapper.countHistory(userId, deduplicate);
        long offset = (page - 1L) * pageSize;
        List<PlayHistoryItemVO> items = offset < total
                ? eventMapper.selectHistory(userId, offset, pageSize, deduplicate)
                : List.of();
        return new PlayHistoryPageVO(page, pageSize, total, items);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ListeningReportVO report() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        ListeningReportVO.Totals totals = eventMapper.selectListeningTotals(userId);
        long seconds = totals.totalDurationSeconds();
        BigDecimal minutes = BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        return new ListeningReportVO(totals.totalPlayCount(), seconds, minutes,
                eventMapper.selectTopArtists(userId), eventMapper.selectTopSongs(userId));
    }
}
