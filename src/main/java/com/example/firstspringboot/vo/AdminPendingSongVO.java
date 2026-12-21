package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;

/**
 * 待审核歌曲详情视图，含创作者信息、试听 URL 与封面。
 */
public record AdminPendingSongVO(
        Long id,
        String name,
        String artist,
        String album,
        String genre,
        String cover,
        String previewUrl,
        Integer duration,
        SongAuditStatus auditStatus,
        SongPublishStatus publishStatus,
        String auditRemark,
        Long creatorId,
        String creatorUsername,
        String creatorNickname,
        String creatorAvatar,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {
    public static AdminPendingSongVO from(Song song, User creator, String previewUrl) {
        return new AdminPendingSongVO(
                song.getId(),
                song.getName(),
                song.getArtist(),
                song.getAlbum(),
                song.getGenre(),
                song.getCover(),
                previewUrl,
                song.getDuration(),
                song.getAuditStatus(),
                song.getPublishStatus(),
                song.getAuditRemark(),
                song.getCreatorId(),
                creator == null ? null : creator.getUsername(),
                creator == null ? null : creator.getNickname(),
                creator == null ? null : creator.getAvatar(),
                song.getCreateTime(),
                song.getUpdateTime()
        );
    }
}
