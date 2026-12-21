package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AccountAccessService {
    private final UserMapper users;
    private final AccountRoleCache roleCache;

    @Transactional
    public Access change(Long userId, UserRole requestedRole, Boolean enabled) {
        if (userId == null || userId <= 0 || (requestedRole == null && enabled == null)) {
            throw new IllegalArgumentException("请指定有效账号和需要变更的权限或状态");
        }
        if (requestedRole != null && requestedRole != UserRole.USER) {
            throw new IllegalArgumentException("此接口仅支持将创作者降为普通用户");
        }
        User user = users.selectForSessionUpdate(userId);
        if (user == null) {
            throw new BusinessException("账号不存在");
        }
        if (user.getRole() == UserRole.ADMIN) {
            throw new BusinessException("此接口仅管理普通用户和创作者");
        }

        UserRole role = requestedRole == null ? user.getRole() : requestedRole;
        Integer status = user.getStatus();
        if (enabled != null) {
            status = enabled ? 1 : 0;
        }
        if (role != user.getRole() || !Objects.equals(status, user.getStatus())) {
            roleCache.fenceUntilTransactionEnds(userId);
            int changed = users.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, userId)
                    .set(User::getRole, role)
                    .set(User::getStatus, status));
            if (changed != 1) {
                throw new BusinessException("账号权限未更新，请刷新后重试");
            }
        }
        return new Access(userId, role, Integer.valueOf(1).equals(status));
    }

    public record Access(Long userId, UserRole role, boolean enabled) {
    }
}
