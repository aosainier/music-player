package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LyricRollbackDTO {

    @NotBlank(message = "歌词版本不能为空")
    @Size(max = 64, message = "歌词版本不能超过64个字符")
    private String revision;
}
