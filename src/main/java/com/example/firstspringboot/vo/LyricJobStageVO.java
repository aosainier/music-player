package com.example.firstspringboot.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌词生成任务的执行阶段记录
 */
@Data
public class LyricJobStageVO {

    private long id;

    private int attempt;

    private String stage;

    private String failureReason;

    private LocalDateTime createdAt;
}
