package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创作者作品与播放数据概览
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorStatsOverviewVO {

    private long songCount;

    private long totalPlayCount;

    private long totalLikeCount;

    private long yesterdayPlayCount;
}
