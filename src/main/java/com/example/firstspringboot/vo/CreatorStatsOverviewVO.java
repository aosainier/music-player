package com.example.firstspringboot.vo;

public record CreatorStatsOverviewVO(
        long songCount,
        long totalPlayCount,
        long totalLikeCount,
        long yesterdayPlayCount
) {
}
