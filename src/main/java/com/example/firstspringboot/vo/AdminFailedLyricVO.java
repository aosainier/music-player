package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 后台歌词生成失败的任务记录
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminFailedLyricVO {

    private Long jobId;

    private Long songId;

    private String songName;

    private String artist;

    private int attempts;

    private String failureReason;
}
