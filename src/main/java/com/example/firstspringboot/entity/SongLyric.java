package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌曲歌词实体类
 */
@Data
@TableName("song_lyric")
public class SongLyric {

    /**
     * 歌曲ID（主键，也是 song.id 外键）
     */
    @TableId(type = IdType.INPUT)
    private Long songId;

    /**
     * LRC 歌词原文
     */
    private String lrcContent;

    /**
     * 原始正确歌词（纯文本，每行一句，对齐输入源；失败不覆盖）
     */
    private String rawContent;

    /**
     * 来源：manual（人工核验，可信）
     */
    private String source;

    /**
     * 整体时间偏移（秒），正数表示歌词整体延后
     */
    private Double lyricOffset;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
