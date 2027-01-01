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
 * 管理员审核歌曲后的状态返回视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSongAuditVO {

    private Long id;
    private String name;
    private SongAuditStatus auditStatus;
    private SongPublishStatus publishStatus;
    private SongModerationStatus moderationStatus;
    private String auditRemark;
    private String banReason;
    private LocalDateTime bannedAt;
    private Long bannedBy;
    private LocalDateTime updateTime;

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
