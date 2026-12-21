package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;

/**
 * 创作者作品视图，包含审核状态、上下架状态与最新 AI 歌词任务状态。
 */
public record CreatorSongVO(
        Long id,
        String name,
        String artist,
        String album,
        String genre,
        String cover,
        String url,
        Integer duration,
        Long playCount,
        Long likeCount,
        SongAuditStatus auditStatus,
        SongPublishStatus publishStatus,
        SongModerationStatus moderationStatus,
        String auditRemark,
        String banReason,
        LocalDateTime bannedAt,
        String lyricJobStatus,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {
    public static CreatorSongVO from(Song song, String lyricJobStatus) {
        return new CreatorSongVO(
                song.getId(),
                song.getName(),
                song.getArtist(),
                song.getAlbum(),
                song.getGenre(),
                song.getCover(),
                song.getUrl(),
                song.getDuration(),
                song.getPlayCount(),
                song.getLikeCount(),
                song.getAuditStatus(),
                song.getPublishStatus(),
                song.getModerationStatus(),
                song.getAuditRemark(),
                song.getBanReason(),
                song.getBannedAt(),
                lyricJobStatus,
                song.getCreateTime(),
                song.getUpdateTime()
        );
    }
}
