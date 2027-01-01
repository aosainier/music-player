package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户播放历史中的单次播放记录
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlayHistoryItemVO {

    private Long id;

    private Long songId;

    private String name;

    private String artist;

    private String cover;

    private LocalDateTime playedAt;

    /**
     * 本次播放时长（秒）
     */
    private Integer playDurationSeconds;
}
