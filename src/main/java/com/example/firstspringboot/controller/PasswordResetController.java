package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.service.PasswordResetService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

/** 重置入口匿名可访问，业务层校验独立验证码及一次性凭证。 */
@RestController
@RequestMapping("/password-reset")
public class PasswordResetController {
    @Resource
    private PasswordResetService passwordResetService;

    @PostMapping("/send-code")
    public Result<?> sendCode(@RequestBody Map<String, String> body) {
        passwordResetService.sendCode(body.get("phone"), body.get("captchaId"), body.get("captchaCode"));
        return Result.success();
    }

    @PostMapping("/verify")
    public Result<?> verify(@RequestBody Map<String, String> body) {
        return Result.success(Map.of("resetToken", passwordResetService.verifyCode(body.get("phone"), body.get("code"))));
    }

    @PostMapping("/confirm")
    public Result<?> confirm(@RequestBody Map<String, String> body) {
        Long userId = passwordResetService.resetPassword(body.get("resetToken"), body.get("password"));
        return Result.success(Map.of("userId", userId.toString()));
    }
}
