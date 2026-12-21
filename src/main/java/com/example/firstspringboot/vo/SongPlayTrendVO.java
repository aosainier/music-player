package com.example.firstspringboot.vo;

import java.util.List;

public record SongPlayTrendVO(
        Long songId,
        String songName,
        int days,
        long likeCount,
        List<SongDailyTrendPointVO> trend
) {
}
