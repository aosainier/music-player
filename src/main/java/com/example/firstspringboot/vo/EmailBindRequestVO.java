package com.example.firstspringboot.vo;

import lombok.Data;

/**
 * 邮箱绑定申请成功后返回的信息。
 */
@Data
public class EmailBindRequestVO {

    /**
     * 确认绑定时需要提交的申请编号。
     */
    private String requestId;

    /**
     * 申请有效期，单位为秒。
     */
    private int expiresInSeconds;
}
