package com.example.firstspringboot.service;

import com.example.firstspringboot.enums.UserRole;

public interface AccountRoleCache {

    UserRole resolve(Long userId, boolean forceFresh);

    void fenceUntilTransactionEnds(Long userId);
}
