package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import java.util.List;

public record UserThemePlaylistDetailVO(
        Long id, String title, String query, long songCount, LocalDateTime createdAt, List<SongVO> songs
) {
}
