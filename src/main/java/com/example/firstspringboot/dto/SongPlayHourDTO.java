package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayHourDTO {

    private LocalDateTime start;

    private Integer seconds;

    private LocalDateTime lastPlayedAt;
}
