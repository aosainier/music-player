package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneId;

/**
 * 播放统计、排行榜和听歌报告共用的业务时区
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TimeConstants {

    /** 定时任务使用的时区标识 */
    public static final String ZONE_ID = "Asia/Shanghai";

    /** 计算业务日期和时间时使用的时区 */
    public static final ZoneId ZONE = ZoneId.of(ZONE_ID);
}
