package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 有效播放事件实体类
 */
@Data
@TableName("song_play_event")
public class SongPlayEvent {

    /**
     * 播放记录ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 播放事件标识，用于幂等去重
     */
    private String eventId;

    /**
     * 播放用户ID，游客播放时为空
     */
    private Long userId;

    /**
     * 播放设备标识
     */
    private String deviceId;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 有效播放时长（秒）
     */
    private Integer playDuration;

    /**
     * 记录创建时间
     */
    private LocalDateTime createdAt;
}
