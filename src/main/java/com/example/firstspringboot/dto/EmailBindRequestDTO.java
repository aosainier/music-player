package com.example.firstspringboot.dto;

import lombok.Data;
import lombok.ToString;

/** 首次绑定邮箱的申请参数。 */
@Data
public class EmailBindRequestDTO {

    /** 当前账号密码，仅用于验证操作权。 */
    @ToString.Exclude
    private String currentPassword;

    /** 准备绑定的新邮箱。 */
    private String email;
}
