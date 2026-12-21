package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 创作者修改被驳回作品后重新提交审核的请求。
 */
public record CreatorSongResubmitDTO(
        @Size(max = 200, message = "歌名不能超过200个字符")
        String name,
        @Size(max = 100, message = "歌手不能超过100个字符")
        String artist,
        @Size(max = 200, message = "专辑不能超过200个字符")
        String album,
        @Size(max = 64, message = "曲风不能超过64个字符")
        String genre,
        @Min(value = 1, message = "时长须大于0")
        @Max(value = 86400, message = "时长不能超过86400秒")
        Integer duration,
        @Size(max = 500, message = "封面地址不能超过500个字符")
        String coverUrl,
        @Size(max = 50000, message = "参考歌词不能超过50000个字符")
        String rawLyrics
) {
}
