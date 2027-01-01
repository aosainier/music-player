package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.AccountAccessChangeDTO;
import com.example.firstspringboot.service.AccountAccessService;
import com.example.firstspringboot.vo.AccountAccessVO;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountAccessController {
    @Resource
    private AccountAccessService accountAccessService;

    @PatchMapping("/{id}/access")
    public Result<AccountAccessVO> change(@PathVariable("id") Long id, @RequestBody AccountAccessChangeDTO request) {
        return Result.success(accountAccessService.change(id, request.getRole(), request.getEnabled()));
    }
}
