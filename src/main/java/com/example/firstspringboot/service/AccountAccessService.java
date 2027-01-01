package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.AccountAccessVO;
import com.example.firstspringboot.enums.UserRole;

public interface AccountAccessService {

    AccountAccessVO change(Long userId, UserRole requestedRole, Boolean enabled);
}
