package com.example.firstspringboot.vo;

import java.time.LocalDateTime;

public record UserThemePlaylistVO(Long id, String title, String query, long songCount, LocalDateTime createdAt) {
}
