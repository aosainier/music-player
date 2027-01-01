package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 管理员手动重建排行榜的执行结果
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminRankRebuildVO {

    private LocalDate date;

    private Instant updatedAt;

    private Instant attemptedAt;

    private String status;

    private String message;
}
