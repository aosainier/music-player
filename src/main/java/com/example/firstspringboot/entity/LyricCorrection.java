package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("lyric_correction")
public class LyricCorrection {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long songId;
    private Long reporterId;
    private Long timestampMs;
    private String originalText;
    private String suggestedText;
    private String baseRevision;
    private String status;
    private Long reviewedBy;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
