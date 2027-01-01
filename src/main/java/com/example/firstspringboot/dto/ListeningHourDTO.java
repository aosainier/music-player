package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListeningHourDTO {

    private long hourStart;

    @Positive(message = "每小时播放时长必须大于0")
    private int seconds;

    private long lastPlayedAt;
}
