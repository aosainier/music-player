package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员解除歌曲违规封禁请求（解封后歌曲回到待审核且离线状态，复审通过后才可公开）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSongUnbanDTO {

    @Size(max = 1000, message = "解封备注不能超过1000个字符")
    private String remark;
}
