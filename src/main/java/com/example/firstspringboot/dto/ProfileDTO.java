package com.example.firstspringboot.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * 修改个人资料参数
 *
 * 用于接收前端提交的个人资料
 */
@Data
public class ProfileDTO {

    /**
     * 昵称
     */
    @Size(max = 20, message = "昵称最多20字")
    private String nickname;

    /**
     * 个人简介
     */
    @Size(max = 200, message = "个人简介最多200字")
    private String signature;

    /**
     * 性别
     * 0：未知
     * 1：男
     * 2：女
     */
    @Min(value = 0, message = "性别参数无效")
    @Max(value = 2, message = "性别参数无效")
    private Integer gender;

    /**
     * 生日
     */
    @PastOrPresent(message = "生日不能晚于今天")
    private LocalDate birthday;

    /**
     * 省份
     */
    @Size(max = 50, message = "省份最多50字")
    private String province;

    /**
     * 城市
     */
    @Size(max = 50, message = "城市最多50字")
    private String city;

    /**
     * 头像地址
     */
    @Size(max = 255, message = "头像地址最多255字")
    private String avatar;

    // 记录 JSON 实际出现的字段，区分省略与显式 null。
    @JsonIgnore
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private final Set<String> providedFields = new HashSet<>();

    public boolean hasField(String field) {
        return providedFields.contains(field);
    }

    public void setNickname(String value) {
        providedFields.add("nickname");
        this.nickname = value;
    }

    public void setSignature(String value) {
        providedFields.add("signature");
        this.signature = value;
    }

    public void setGender(Integer value) {
        providedFields.add("gender");
        this.gender = value;
    }

    public void setBirthday(LocalDate value) {
        providedFields.add("birthday");
        this.birthday = value;
    }

    public void setProvince(String value) {
        providedFields.add("province");
        this.province = value;
    }

    public void setCity(String value) {
        providedFields.add("city");
        this.city = value;
    }

    public void setAvatar(String value) {
        providedFields.add("avatar");
        this.avatar = value;
    }
}
