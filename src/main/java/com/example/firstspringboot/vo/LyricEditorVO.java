package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 歌词编辑页面的原文、试听地址和版本信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricEditorVO {

    private Long songId;

    private String songName;

    private String previewUrl;

    private String lrcContent;

    /**
     * 歌词整体偏移量（秒）
     */
    private double lyricOffset;

    /**
     * 提交编辑时用于检查歌词是否已变更
     */
    private String revision;
}
