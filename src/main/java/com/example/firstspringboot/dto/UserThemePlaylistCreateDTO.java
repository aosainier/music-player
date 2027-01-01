package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserThemePlaylistCreateDTO {

    @NotBlank(message = "歌单标题不能为空")
    @Size(max = 120, message = "歌单标题不能超过120个字符")
    private String title;

    @NotBlank(message = "主题描述不能为空")
    @Size(max = 300, message = "主题描述不能超过300个字符")
    private String query;

    @NotNull(message = "歌曲列表不能为空")
    @Size(min = 1, max = 50, message = "请选择1至50首歌曲")
    private List<@NotNull(message = "歌曲ID不能为空") @Positive(message = "歌曲ID无效") Long> songIds;
}
