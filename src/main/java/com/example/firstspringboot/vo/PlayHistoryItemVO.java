package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlayHistoryItemVO {

    private Long id;
    private Long songId;
    private String name;
    private String artist;
    private String cover;
    private LocalDateTime playedAt;
    private Integer playDurationSeconds;
}
