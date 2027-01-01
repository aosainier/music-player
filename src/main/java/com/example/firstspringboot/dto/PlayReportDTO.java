package com.example.firstspringboot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlayReportDTO {

    @NotBlank(message = "播放事件标识不能为空")
    @Size(max = 64, message = "播放事件标识最多64个字符")
    private String eventId;

    @NotNull(message = "歌曲ID不能为空")
    @Positive(message = "歌曲ID必须大于0")
    private Long songId;

    @NotNull(message = "播放时长不能为空")
    @PositiveOrZero(message = "播放时长不能小于0")
    private Integer playDuration;

    @NotNull(message = "歌曲时长不能为空")
    @Positive(message = "歌曲时长必须大于0")
    private Integer songDuration;

    @Size(max = 48, message = "分时播放记录不能超过48条")
    private List<@NotNull(message = "分时播放记录不能为null") @Valid ListeningHourDTO> listeningHours;
}
