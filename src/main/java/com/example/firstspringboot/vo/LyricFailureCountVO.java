package com.example.firstspringboot.vo;

import lombok.Data;

/**
 * 按失败原因汇总的歌词任务数量
 */
@Data
public class LyricFailureCountVO {

    private String reason;

    private long count;
}
