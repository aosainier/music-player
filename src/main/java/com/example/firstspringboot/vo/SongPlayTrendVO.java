package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 创作者作品的播放趋势
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayTrendVO {

    private Long songId;

    private String songName;

    private int days;

    private long likeCount;

    /** 按日期升序排列，无播放记录的日期补零 */
    private List<TrendPoint> trend;

    /**
     * 每日播放量
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint {

        private LocalDate date;

        private long playCount;
    }
}
