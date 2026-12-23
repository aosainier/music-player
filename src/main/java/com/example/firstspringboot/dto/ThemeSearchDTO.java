package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ThemeSearchDTO(
        @NotBlank(message = "请输入想听的音乐主题")
        @Size(max = 200, message = "音乐主题最多200个字符") String query,
        @Min(value = 1, message = "推荐数量须至少为1")
        @Max(value = 30, message = "推荐数量不能超过30") Integer limit) {
}
