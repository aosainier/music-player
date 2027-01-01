package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员违规封禁歌曲请求。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSongBanDTO {

    @NotBlank(message = "封禁原因不能为空")
    @Size(max = 1000, message = "封禁原因不能超过1000个字符")
    private String reason;
}
