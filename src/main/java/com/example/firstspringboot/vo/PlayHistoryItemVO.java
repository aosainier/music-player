package com.example.firstspringboot.vo;

import java.time.LocalDateTime;

public record PlayHistoryItemVO(Long id, Long songId, String name, String artist, String cover,
                                LocalDateTime playedAt, Integer playDurationSeconds) {
}
