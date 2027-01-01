package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricEditorVO {

    private Long songId;
    private String songName;
    private String previewUrl;
    private String lrcContent;
    private double lyricOffset;
    private String revision;
}
