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
 * 歌曲每日有效播放统计实体类
 */
@Data
@TableName("song_play_daily_stats")
public class SongPlayDailyStats {

    /**
     * 统计记录ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 统计日期
     */
    private LocalDate statDate;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 当日有效播放次数
     */
    private Integer playCount;

    /**
     * 更新时间，由数据库维护
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
