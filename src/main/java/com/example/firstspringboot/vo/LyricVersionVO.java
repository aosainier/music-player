package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricVersionVO {

    private Long id;
    private String action;
    private String lrcContent;
    private double lyricOffset;
    private LocalDateTime createdAt;
}
