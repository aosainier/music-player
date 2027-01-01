package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Data
public class RegisterDTO {

    /**
     * 用户名
     */
    @NotBlank(message = "请输入用户名")
    @Size(min = 3, max = 20, message = "用户名长度必须为3至20位")
    private String username;

    /**
     * 密码
     */
    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 20, message = "密码长度必须为6至20位")
    @ToString.Exclude
    private String password;

    private String captchaId;

    @ToString.Exclude
    private String captchaCode;
}