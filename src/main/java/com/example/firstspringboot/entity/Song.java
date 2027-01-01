package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌曲实体类
 */
@Data
@TableName("song")
public class Song {

    /**
     * 歌曲ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌名
     */
    private String name;

    /**
     * 歌手
     */
    private String artist;

    /**
     * 专辑
     */
    private String album;

    /**
     * 曲风
     */
    private String genre;

    /**
     * 封面地址
     */
    private String cover;

    /**
     * 音频地址
     */
    private String url;

    /**
     * 时长（秒），列表展示用，空则前端显示 --
     */
    private Integer duration;

    /**
     * 播放次数，排行榜数据源
     */
    private Long playCount;

    /**
     * 喜欢次数，冗余自 song_like
     */
    private Long likeCount;

    /**
     * 创作者ID，历史曲库中的歌曲可为空
     */
    private Long creatorId;

    /**
     * 审核状态
     */
    private SongAuditStatus auditStatus;

    /**
     * 发布状态
     */
    private SongPublishStatus publishStatus;

    /**
     * 封禁状态
     */
    private SongModerationStatus moderationStatus = SongModerationStatus.NORMAL;

    /**
     * 审核备注
     */
    private String auditRemark;

    /**
     * 封禁原因
     */
    private String banReason;

    /**
     * 封禁时间
     */
    private LocalDateTime bannedAt;

    /**
     * 执行封禁的管理员ID
     */
    private Long bannedBy;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
