package com.example.firstspringboot.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayHourDTO {

    private LocalDateTime start;
    private Integer seconds;
    private LocalDateTime lastPlayedAt;
}
