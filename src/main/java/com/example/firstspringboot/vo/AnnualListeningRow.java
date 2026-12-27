package com.example.firstspringboot.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 按北京时间的日期、小时和歌曲聚合。只有播放器分时样本提供 lastPlayedAt。 */
public record AnnualListeningRow(LocalDate statDate, Integer hourOfDay, Long songId, String name,
                                 String artist, String genre, Long seconds, Long playCount,
                                 Long trackedSeconds, Long legacySeconds, LocalDateTime lastPlayedAt) {}
