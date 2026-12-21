package com.example.firstspringboot.vo;

import java.time.Instant;
import java.time.LocalDate;

public record AdminRankRebuildVO(LocalDate date, Instant updatedAt, Instant attemptedAt,
                                 String status, String message) {
}
