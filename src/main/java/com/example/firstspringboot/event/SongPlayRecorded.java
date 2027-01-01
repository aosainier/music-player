package com.example.firstspringboot.event;

import java.time.LocalDate;
import java.time.ZoneId;

/** 有效播放所属的榜单日期，在入库时确定。 */
public record SongPlayRecorded(Long songId, LocalDate day) {
    public static final String ZONE_ID = "Asia/Shanghai";
    public static final ZoneId ZONE = ZoneId.of(ZONE_ID);
}
