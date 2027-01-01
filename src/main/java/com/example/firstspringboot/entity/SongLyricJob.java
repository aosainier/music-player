package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 歌曲歌词生成任务实体类
 */
@Data
@TableName("song_lyric_job")
public class SongLyricJob {

    /**
     * 任务ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 任务对应的音频版本
     */
    private String audioVersion;

    /**
     * 任务状态
     */
    private String status;

    /**
     * 已尝试执行的次数
     */
    private Integer attempts = 0;

    /**
     * 用于歌词对齐的参考文本
     */
    private String referenceText;

    /**
     * 生成的 LRC 歌词
     */
    private String lrcContent;

    /**
     * 任务失败原因
     */
    private String failureReason;
}
