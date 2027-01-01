package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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

    /**
     * 歌曲时长（秒）
     */
    private Integer duration;

    private Long playCount;

    private Long likeCount;

    private SongAuditStatus auditStatus;

    private SongPublishStatus publishStatus;

    private SongModerationStatus moderationStatus;

    private String auditRemark;

    private String banReason;

    private LocalDateTime bannedAt;

    /**
     * 最近一次歌词生成任务的状态
     */
    private String lyricJobStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public static CreatorSongVO from(Song song, String lyricJobStatus) {
        CreatorSongVO vo = new CreatorSongVO();
        vo.setId(song.getId());
        vo.setName(song.getName());
        vo.setArtist(song.getArtist());
        vo.setAlbum(song.getAlbum());
        vo.setGenre(song.getGenre());
        vo.setCover(song.getCover());
        vo.setUrl(song.getUrl());
        vo.setDuration(song.getDuration());
        vo.setPlayCount(song.getPlayCount());
        vo.setLikeCount(song.getLikeCount());
        vo.setAuditStatus(song.getAuditStatus());
        vo.setPublishStatus(song.getPublishStatus());
        vo.setModerationStatus(song.getModerationStatus());
        vo.setAuditRemark(song.getAuditRemark());
        vo.setBanReason(song.getBanReason());
        vo.setBannedAt(song.getBannedAt());
        vo.setLyricJobStatus(lyricJobStatus);
        vo.setCreateTime(song.getCreateTime());
        vo.setUpdateTime(song.getUpdateTime());
        return vo;
    }
}
