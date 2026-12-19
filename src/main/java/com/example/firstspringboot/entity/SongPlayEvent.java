package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 有效播放事件明细。
 */
@Data
@TableName("song_play_event")
public class SongPlayEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用于幂等去重的播放事件标识。 */
    private String eventId;

    /** 游客播放时为空。 */
    private Long userId;

    private String deviceId;

    private Long songId;

    /** 有效播放时长，单位为秒。 */
    private Integer playDuration;

    private LocalDateTime createdAt;
}
