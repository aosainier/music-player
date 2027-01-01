package com.example.firstspringboot.vo;

import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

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
