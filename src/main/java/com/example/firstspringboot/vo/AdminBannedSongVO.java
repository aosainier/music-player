package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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

    /**
     * 执行封禁的管理员ID
     */
    private Long bannedBy;

    public static AdminBannedSongVO from(Song song, User creator) {
        AdminBannedSongVO vo = new AdminBannedSongVO();
        vo.setId(song.getId());
        vo.setName(song.getName());
        vo.setArtist(song.getArtist());
        vo.setAlbum(song.getAlbum());
        vo.setCover(song.getCover());
        vo.setCreatorId(song.getCreatorId());
        vo.setCreatorUsername(creator == null ? null : creator.getUsername());
        vo.setCreatorNickname(creator == null ? null : creator.getNickname());
        vo.setAuditStatus(song.getAuditStatus());
        vo.setPublishStatus(song.getPublishStatus());
        vo.setModerationStatus(song.getModerationStatus());
        vo.setBanReason(song.getBanReason());
        vo.setBannedAt(song.getBannedAt());
        vo.setBannedBy(song.getBannedBy());
        return vo;
    }
}
