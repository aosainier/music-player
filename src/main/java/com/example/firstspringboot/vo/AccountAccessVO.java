package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户账号的角色与启用状态
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountAccessVO {

    private Long userId;

    private UserRole role;

    private boolean enabled;
}
