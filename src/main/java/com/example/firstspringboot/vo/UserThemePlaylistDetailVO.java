package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserThemePlaylistDetailVO {

    private Long id;
    private String title;
    private String query;
    private long songCount;
    private LocalDateTime createdAt;
    private List<SongVO> songs;
}
