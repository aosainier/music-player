package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 管理员修改账号角色和启用状态的请求。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountAccessChangeDTO {

    private UserRole role;
    private Boolean enabled;
}
