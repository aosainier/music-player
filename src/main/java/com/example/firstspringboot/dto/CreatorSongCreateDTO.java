package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创作者提交新音乐作品请求参数。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorSongCreateDTO {

    @NotBlank(message = "歌名不能为空")
    @Size(max = 200, message = "歌名不能超过200个字符")
    private String name;

    @Size(max = 100, message = "歌手名不能超过100个字符")
    private String artist;

    @Size(max = 200, message = "专辑名不能超过200个字符")
    private String album;

    @Size(max = 64, message = "曲风不能超过64个字符")
    private String genre;

    @NotNull(message = "时长不能为空")
    @Positive(message = "时长必须大于0秒")
    @Max(value = 86400, message = "时长不能超过86400秒")
    private Integer duration;

    @NotBlank(message = "音频对象键不能为空")
    @Size(max = 512, message = "音频对象键不能超过512个字符")
    private String audioObjectKey;

    @Size(max = 500, message = "封面地址不能超过500个字符")
    private String coverUrl;

    @Size(max = 50000, message = "参考歌词不能超过50000个字符")
    private String rawLyrics;
}
