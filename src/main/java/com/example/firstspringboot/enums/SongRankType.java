package com.example.firstspringboot.enums;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.Locale;

public enum SongRankType {
    DAY, WEEK, MONTH, NEW, SURGE;

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("uuuuMM", Locale.ROOT);

    public String key(LocalDate day) {
        String period = switch (this) {
            case DAY, SURGE -> day.format(DateTimeFormatter.BASIC_ISO_DATE);
            case WEEK -> String.format(Locale.ROOT, "%04d%02d",
                    day.get(WeekFields.ISO.weekBasedYear()), day.get(WeekFields.ISO.weekOfWeekBasedYear()));
            case MONTH -> day.format(MONTH_FORMAT);
            case NEW -> throw new IllegalArgumentException("新歌榜使用日榜热度");
        };
        return "rank:song:" + name().toLowerCase(Locale.ROOT) + ":" + period;
    }
}
