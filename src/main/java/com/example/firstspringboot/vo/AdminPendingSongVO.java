package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 待审核歌曲详情视图，含创作者信息、试听 URL 与封面。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminPendingSongVO {

    private Long id;
    private String name;
    private String artist;
    private String album;
    private String genre;
    private String cover;
    private String previewUrl;
    private Integer duration;
    private SongAuditStatus auditStatus;
    private SongPublishStatus publishStatus;
    private String auditRemark;
    private Long creatorId;
    private String creatorUsername;
    private String creatorNickname;
    private String creatorAvatar;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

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
