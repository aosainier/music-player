package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorStatsOverviewVO {

    private long songCount;
    private long totalPlayCount;
    private long totalLikeCount;
    private long yesterdayPlayCount;
}
