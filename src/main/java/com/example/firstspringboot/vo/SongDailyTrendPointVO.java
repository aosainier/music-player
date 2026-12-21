package com.example.firstspringboot.vo;

import java.time.LocalDate;

public record SongDailyTrendPointVO(LocalDate date, long playCount) {
}
