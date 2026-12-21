package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理员违规封禁歌曲请求。
 */
public record AdminSongBanDTO(
        @NotBlank(message = "封禁原因不能为空")
        @Size(max = 1000, message = "封禁原因不能超过1000个字符")
        String reason
) {
}
