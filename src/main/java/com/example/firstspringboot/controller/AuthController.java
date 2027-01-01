package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.PasswordResetService;
import com.example.firstspringboot.service.PhoneAuthService;
import com.example.firstspringboot.service.UserService;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.RefreshTokenVO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class AuthController {

    @Resource
    private AuthSessionService authSessionService;

    @Resource
    private UserService userService;

    @Resource
    private CaptchaService captchaService;

    @Resource
    private PhoneAuthService phoneAuthService;

    @Resource
    private PasswordResetService passwordResetService;

    @PostMapping("/user/register")
    public Result<?> register(@Valid @RequestBody RegisterDTO registerDTO) {
        userService.register(registerDTO);
        return Result.success();
    }

    @PostMapping("/user/login")
    public Result<LoginVO> login(@RequestBody LoginDTO loginDTO) {
        return Result.success(userService.login(loginDTO));
    }

    @PostMapping("/user/send-code")
    public Result<?> sendCode(@RequestBody Map<String, String> data) {
        // Service 内统一执行限流、人机校验和短信发码
        phoneAuthService.sendCode(data.get("phone"), data.get("captchaId"), data.get("captchaCode"));
        return Result.success();
    }

    @PostMapping("/user/phone-login")
    public Result<LoginVO> phoneLogin(@RequestBody Map<String, String> data) {
        return Result.success(
                phoneAuthService.phoneLogin(
                        data.get("phone"),
                        data.get("code"), data.get("captchaId"), data.get("captchaCode")
                )
        );
    }

    @PostMapping("/auth/refresh")
    public Result<RefreshTokenVO> refresh(@RequestBody Map<String, String> body) {
        String refreshToken = body == null ? null : body.get("refreshToken");
        return Result.success(authSessionService.refresh(refreshToken));
    }

    @GetMapping("/captcha")
    public Result<Map<String, String>> generate(
            @RequestParam(value = "previousCaptchaId", required = false) String previousCaptchaId,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        return Result.success(captchaService.generate(previousCaptchaId));
    }

    @PostMapping("/user/logout")
    public Result<?> logout() {
        userService.logout();
        return Result.success();
    }

    @PostMapping("/password-reset/send-code")
    public Result<?> sendResetCode(@RequestBody Map<String, String> body) {
        passwordResetService.sendCode(body.get("phone"), body.get("captchaId"), body.get("captchaCode"));
        return Result.success();
    }

    @PostMapping("/password-reset/verify")
    public Result<?> verifyResetCode(@RequestBody Map<String, String> body) {
        return Result.success(Map.of("resetToken", passwordResetService.verifyCode(body.get("phone"), body.get("code"))));
    }

    @PostMapping("/password-reset/confirm")
    public Result<?> resetPassword(@RequestBody Map<String, String> body) {
        Long userId = passwordResetService.resetPassword(body.get("resetToken"), body.get("password"));
        return Result.success(Map.of("userId", userId.toString()));
    }
}
