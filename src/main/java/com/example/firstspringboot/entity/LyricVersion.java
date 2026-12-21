package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("lyric_version")
public class LyricVersion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long songId;
    private Long editorId;
    private String action;
    private String lrcContent;
    private Double lyricOffset;
    private LocalDateTime createdAt;
}
