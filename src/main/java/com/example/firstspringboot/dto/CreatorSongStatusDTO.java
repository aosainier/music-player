package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.SongPublishStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创作者切换作品上下架状态请求参数。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorSongStatusDTO {

    @NotNull(message = "上下架状态不能为空")
    private SongPublishStatus publishStatus;
}
