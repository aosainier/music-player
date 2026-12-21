package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.SongPublishStatus;
import jakarta.validation.constraints.NotNull;

/**
 * 创作者切换作品上下架状态请求参数。
 */
public record CreatorSongStatusDTO(
        @NotNull(message = "上下架状态不能为空")
        SongPublishStatus publishStatus
) {
}
