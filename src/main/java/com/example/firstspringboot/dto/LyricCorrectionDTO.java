package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LyricCorrectionDTO {

    @NotNull(message = "歌曲ID不能为空")
    @Positive(message = "歌曲ID必须大于0")
    private Long songId;

    @NotNull(message = "歌词时间戳不能为空")
    @PositiveOrZero(message = "歌词时间戳不能为负数")
    @Max(value = 59_999_999, message = "歌词时间戳不能超过59999999毫秒")
    private Long timestampMs;

    @NotBlank(message = "原歌词不能为空")
    @Size(max = 1000, message = "原歌词不能超过1000个字符")
    private String originalText;

    @NotBlank(message = "建议歌词不能为空")
    @Size(max = 1000, message = "建议歌词不能超过1000个字符")
    private String suggestedText;
}
