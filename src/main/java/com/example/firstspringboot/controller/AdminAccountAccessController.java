package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.service.AccountAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAccountAccessController {
    private final AccountAccessService accessService;

    @PatchMapping("/{id}/access")
    public Result<AccountAccessService.Access> change(@PathVariable("id") Long id, @RequestBody Change request) {
        return Result.success(accessService.change(id, request.role(), request.enabled()));
    }

    public record Change(UserRole role, Boolean enabled) {
    }
}
