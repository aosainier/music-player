package com.example.firstspringboot.mapper;

import java.time.LocalDate;

public record DailyPlayStat(LocalDate statDate, Long playCount) {
}
