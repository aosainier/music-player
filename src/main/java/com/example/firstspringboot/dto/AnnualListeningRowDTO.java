package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 按北京时间的日期、小时和歌曲聚合。只有播放器分时样本提供 lastPlayedAt。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnnualListeningRowDTO {

    private LocalDate statDate;

    private Integer hourOfDay;

    private Long songId;

    private String name;

    private String artist;

    private String genre;

    private Long seconds;

    private Long playCount;

    private Long trackedSeconds;

    private Long legacySeconds;

    private LocalDateTime lastPlayedAt;
}
