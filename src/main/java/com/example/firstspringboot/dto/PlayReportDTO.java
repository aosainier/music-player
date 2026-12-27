package com.example.firstspringboot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PlayReportDTO(
        @NotBlank(message = "播放事件标识不能为空")
        @Size(max = 64, message = "播放事件标识最多64个字符") String eventId,
        @NotNull(message = "歌曲ID不能为空")
        @Positive(message = "歌曲ID必须大于0") Long songId,
        @NotNull(message = "播放时长不能为空")
        @PositiveOrZero(message = "播放时长不能小于0") Integer playDuration,
        @NotNull(message = "歌曲时长不能为空")
        @Positive(message = "歌曲时长必须大于0") Integer songDuration,
        @Size(max = 48) List<@NotNull @Valid ListeningHour> listeningHours
) {
    public PlayReportDTO(String eventId, Long songId, Integer playDuration, Integer songDuration) {
        this(eventId, songId, playDuration, songDuration, null);
    }

    public record ListeningHour(long hourStart, @Positive int seconds, long lastPlayedAt) {}
}
