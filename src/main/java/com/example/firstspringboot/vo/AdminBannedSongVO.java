package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员端违规封禁歌曲视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminBannedSongVO {

    private Long id;
    private String name;
    private String artist;
    private String album;
    private String cover;
    private Long creatorId;
    private String creatorUsername;
    private String creatorNickname;
    private SongAuditStatus auditStatus;
    private SongPublishStatus publishStatus;
    private SongModerationStatus moderationStatus;
    private String banReason;
    private LocalDateTime bannedAt;
    private Long bannedBy;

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
