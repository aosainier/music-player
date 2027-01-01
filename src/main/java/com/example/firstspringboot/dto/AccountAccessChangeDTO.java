package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.UserRole;
import lombok.Data;

/** 管理员修改账号角色和启用状态的请求。 */
@Data
public class AccountAccessChangeDTO {

    private UserRole role;

    private Boolean enabled;
}
