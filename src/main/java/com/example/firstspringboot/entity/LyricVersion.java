package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌词版本实体类
 */
@Data
@TableName("lyric_version")
public class LyricVersion {

    /**
     * 版本ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 编辑人ID
     */
    private Long editorId;

    /**
     * 生成该版本的操作类型
     */
    private String action;

    /**
     * 该版本的 LRC 歌词
     */
    private String lrcContent;

    /**
     * 整体时间偏移（秒），正数表示歌词整体延后
     */
    private Double lyricOffset;

    /**
     * 版本创建时间
     */
    private LocalDateTime createdAt;
}
