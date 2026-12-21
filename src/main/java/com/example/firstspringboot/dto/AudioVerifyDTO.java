package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 音频直传完成后的服务端校验请求。
 */
public record AudioVerifyDTO(
        @NotBlank(message = "音频对象键不能为空")
        @Size(max = 512, message = "音频对象键不能超过512个字符")
        String objectKey
) {
}
