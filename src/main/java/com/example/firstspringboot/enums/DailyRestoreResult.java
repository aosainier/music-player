package com.example.firstspringboot.enums;

/**
 * 从每日播放统计恢复 Redis 歌曲日榜的结果
 */
public enum DailyRestoreResult {

    /**
     * 日榜已恢复
     */
    SUCCESS,

    /**
     * 当日没有可用于恢复的播放统计
     */
    EMPTY,

    /**
     * 日榜已存在，保留现有数据
     */
    ALREADY_PRESENT
}
