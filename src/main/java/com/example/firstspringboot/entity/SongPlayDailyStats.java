package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 歌曲每日有效播放汇总。
 */
@Data
@TableName("song_play_daily_stats")
public class SongPlayDailyStats {

    @TableId(type = IdType.AUTO)
    private Long id;

    private LocalDate statDate;

    private Long songId;

    private Integer playCount;

    /** 由数据库在记录更新时维护。 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
