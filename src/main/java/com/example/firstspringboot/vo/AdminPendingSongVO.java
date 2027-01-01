package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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

    /**
     * 歌曲时长（秒）
     */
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
        AdminPendingSongVO vo = new AdminPendingSongVO();
        vo.setId(song.getId());
        vo.setName(song.getName());
        vo.setArtist(song.getArtist());
        vo.setAlbum(song.getAlbum());
        vo.setGenre(song.getGenre());
        vo.setCover(song.getCover());
        vo.setPreviewUrl(previewUrl);
        vo.setDuration(song.getDuration());
        vo.setAuditStatus(song.getAuditStatus());
        vo.setPublishStatus(song.getPublishStatus());
        vo.setAuditRemark(song.getAuditRemark());
        vo.setCreatorId(song.getCreatorId());
        vo.setCreatorUsername(creator == null ? null : creator.getUsername());
        vo.setCreatorNickname(creator == null ? null : creator.getNickname());
        vo.setCreatorAvatar(creator == null ? null : creator.getAvatar());
        vo.setCreateTime(song.getCreateTime());
        vo.setUpdateTime(song.getUpdateTime());
        return vo;
    }
}
