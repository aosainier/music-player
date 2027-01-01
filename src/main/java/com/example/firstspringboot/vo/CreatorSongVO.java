package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创作者作品视图，包含审核状态、上下架状态与最新 AI 歌词任务状态。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorSongVO {

    private Long id;
    private String name;
    private String artist;
    private String album;
    private String genre;
    private String cover;
    private String url;
    private Integer duration;
    private Long playCount;
    private Long likeCount;
    private SongAuditStatus auditStatus;
    private SongPublishStatus publishStatus;
    private SongModerationStatus moderationStatus;
    private String auditRemark;
    private String banReason;
    private LocalDateTime bannedAt;
    private String lyricJobStatus;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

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
