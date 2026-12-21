package com.example.firstspringboot.enums;

/**
 * 歌曲合规封禁状态，与审核状态（auditStatus）和创作者主动上下架（publishStatus）解耦。
 */
public enum SongModerationStatus {
    NORMAL,
    BANNED
}
