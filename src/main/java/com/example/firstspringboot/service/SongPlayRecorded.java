package com.example.firstspringboot.service;

import java.time.LocalDate;
import java.time.ZoneId;

/** 有效播放所属的榜单日期，在入库时确定。 */
public record SongPlayRecorded(Long songId, LocalDate day) {
    static final String ZONE_ID = "Asia/Shanghai";
    static final ZoneId ZONE = ZoneId.of(ZONE_ID);
}
