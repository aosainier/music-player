package com.example.firstspringboot.dto;

import lombok.Data;
import lombok.ToString;

@Data
public class LoginDTO {

    /**
     * 用户名
     */
    private String username;

    /**
     * 密码
     */
    @ToString.Exclude
    private String password;

    private String captchaId;

    @ToString.Exclude
    private String captchaCode;
}