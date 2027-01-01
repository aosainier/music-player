package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.UserRole;
import lombok.Data;

import java.time.LocalDate;

/**
 * 当前登录用户信息
 */
@Data
public class UserInfoVO {

    /**
     * 是否已记录邮箱，不代表已验证邮箱控制权
     */
    private boolean emailBound;

    /**
     * 是否已绑定手机号
     */
    private boolean phoneBound;

    /**
     * 手机号只返回脱敏展示值
     */
    private String maskedPhone;

    /**
     * 仅供展示的脱敏邮箱，不返回完整地址
     */
    private String maskedEmail;

    /**
     * 用户ID
     */
    private Long id;

    /**
     * 登录账号
     */
    private String username;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 头像
     */
    private String avatar;

    /**
     * 生日
     */
    private LocalDate birthday;

    /**
     * 性别：0未知，1男，2女
     */
    private Integer gender;

    /**
     * 省份
     */
    private String province;

    /**
     * 城市
     */
    private String city;

    /**
     * 个人简介
     */
    private String signature;

    /**
     * 账号角色（USER / CREATOR / ADMIN）
     */
    private UserRole role;
}
