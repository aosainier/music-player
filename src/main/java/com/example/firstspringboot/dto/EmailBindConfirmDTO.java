package com.example.firstspringboot.dto;

import lombok.Data;
import lombok.ToString;

/** 确认首次绑定邮箱的请求参数。 */
@Data
public class EmailBindConfirmDTO {

    /** 申请接口返回的编号。 */
    private String requestId;

    /** 用户提交的六位验证码。 */
    @ToString.Exclude
    private String code;
}
