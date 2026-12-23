package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserThemePlaylistCreateDTO(
        @NotBlank(message = "歌单标题不能为空")
        @Size(max = 120, message = "歌单标题不能超过120个字符")
        String title,
        @NotBlank(message = "主题描述不能为空")
        @Size(max = 300, message = "主题描述不能超过300个字符")
        String query,
        @NotNull(message = "歌曲列表不能为空")
        @Size(min = 1, max = 50, message = "请选择1至50首歌曲")
        List<@NotNull(message = "歌曲ID不能为空") @Positive(message = "歌曲ID无效") Long> songIds
) {
}
