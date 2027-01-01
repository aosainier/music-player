package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌词纠错实体类
 */
@Data
@TableName("lyric_correction")
public class LyricCorrection {

    /**
     * 纠错ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 提交纠错的用户ID
     */
    private Long reporterId;

    /**
     * 待纠正歌词行的时间戳（毫秒）
     */
    private Long timestampMs;

    /**
     * 原歌词文本
     */
    private String originalText;

    /**
     * 建议修改后的歌词文本
     */
    private String suggestedText;

    /**
     * 提交纠错时的歌词版本标识
     */
    private String baseRevision;

    /**
     * 纠错审核状态
     */
    private String status;

    /**
     * 审核人ID
     */
    private Long reviewedBy;

    /**
     * 提交时间
     */
    private LocalDateTime createdAt;

    /**
     * 审核时间
     */
    private LocalDateTime reviewedAt;
}
