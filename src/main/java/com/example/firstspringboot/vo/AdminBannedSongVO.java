package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;

/**
 * 管理员端违规封禁歌曲视图。
 */
public record AdminBannedSongVO(
        Long id,
        String name,
        String artist,
        String album,
        String cover,
        Long creatorId,
        String creatorUsername,
        String creatorNickname,
        SongAuditStatus auditStatus,
        SongPublishStatus publishStatus,
        SongModerationStatus moderationStatus,
        String banReason,
        LocalDateTime bannedAt,
        Long bannedBy
) {
    public static AdminBannedSongVO from(Song song, User creator) {
        return new AdminBannedSongVO(
                song.getId(),
                song.getName(),
                song.getArtist(),
                song.getAlbum(),
                song.getCover(),
                song.getCreatorId(),
                creator == null ? null : creator.getUsername(),
                creator == null ? null : creator.getNickname(),
                song.getAuditStatus(),
                song.getPublishStatus(),
                song.getModerationStatus(),
                song.getBanReason(),
                song.getBannedAt(),
                song.getBannedBy()
        );
    }
}
