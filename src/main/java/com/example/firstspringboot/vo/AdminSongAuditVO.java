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

    /**
     * 执行封禁的管理员ID
     */
    private Long bannedBy;

    private LocalDateTime updateTime;

    public static AdminSongAuditVO from(Song song) {
        AdminSongAuditVO vo = new AdminSongAuditVO();
        vo.setId(song.getId());
        vo.setName(song.getName());
        vo.setAuditStatus(song.getAuditStatus());
        vo.setPublishStatus(song.getPublishStatus());
        vo.setModerationStatus(song.getModerationStatus());
        vo.setAuditRemark(song.getAuditRemark());
        vo.setBanReason(song.getBanReason());
        vo.setBannedAt(song.getBannedAt());
        vo.setBannedBy(song.getBannedBy());
        vo.setUpdateTime(song.getUpdateTime());
        return vo;
    }
}
