package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;

/**
 * 管理员审核歌曲后的状态返回视图。
 */
public record AdminSongAuditVO(
        Long id,
        String name,
        SongAuditStatus auditStatus,
        SongPublishStatus publishStatus,
        SongModerationStatus moderationStatus,
        String auditRemark,
        String banReason,
        LocalDateTime bannedAt,
        Long bannedBy,
        LocalDateTime updateTime
) {
    public static AdminSongAuditVO from(Song song) {
        return new AdminSongAuditVO(
                song.getId(),
                song.getName(),
                song.getAuditStatus(),
                song.getPublishStatus(),
                song.getModerationStatus(),
                song.getAuditRemark(),
                song.getBanReason(),
                song.getBannedAt(),
                song.getBannedBy(),
                song.getUpdateTime()
        );
    }
}
