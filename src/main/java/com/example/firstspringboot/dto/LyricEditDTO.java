package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LyricEditDTO {

    @NotBlank(message = "歌词版本不能为空")
    @Size(max = 64, message = "歌词版本不能超过64个字符")
    private String revision;

    @NotBlank(message = "歌词内容不能为空")
    @Size(max = 150_000, message = "歌词内容不能超过150000个字符")
    private String lrcContent;

    @NotNull(message = "歌词偏移量不能为空")
    private Double lyricOffset;
}
