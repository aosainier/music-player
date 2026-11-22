package com.example.firstspringboot.service;

/** 首次绑定邮箱的业务接口。 */
public interface EmailBindService {

    /** 验证当前密码并创建绑定申请，返回申请编号。 */
    String request(String password, String inputEmail);

    /** 核对并消费验证码，将申请中的邮箱保存到当前账号。 */
    void confirm(String requestId, String code);
}