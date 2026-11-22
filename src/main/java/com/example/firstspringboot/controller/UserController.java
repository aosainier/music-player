package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.ProfileDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.service.PhoneAuthService;
import com.example.firstspringboot.service.UserService;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.UserInfoVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private UserService userService;

    /** 手机号/短信域：发码、短信登录与手机绑定，接口路径保持不变 */
    @Resource
    private PhoneAuthService phoneAuthService;

    @PostMapping("/register")
    public Result<?> register(@Valid @RequestBody RegisterDTO registerDTO) {
        userService.register(registerDTO);
        return Result.success();
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginDTO loginDTO) {
        return Result.success(userService.login(loginDTO));
    }

    @PostMapping("/send-code")
    public Result<?> sendCode(@RequestBody Map<String, String> data) {
        // Service 内统一执行限流、人机校验和短信发码
        phoneAuthService.sendCode(data.get("phone"), data.get("captchaId"), data.get("captchaCode"));
        return Result.success();
    }

    @PostMapping("/phone-login")
    public Result<LoginVO> phoneLogin(@RequestBody Map<String, String> data) {
        return Result.success(
                phoneAuthService.phoneLogin(
                        data.get("phone"),
                        data.get("code"), data.get("captchaId"), data.get("captchaCode")
                )
        );
    }

    @PostMapping("/phone-bind/send-code")
    public Result<?> sendPhoneBindCode(@RequestBody Map<String, String> body) {
        phoneAuthService.sendPhoneBindCode(body.get("phone"), body.get("currentPassword"),
                body.get("captchaId"), body.get("captchaCode"));
        return Result.success();
    }

    @PostMapping("/phone-bind/confirm")
    public Result<UserInfoVO> bindPhone(@RequestBody Map<String, String> body) {
        return Result.success(phoneAuthService.bindPhone(body.get("phone"), body.get("code")));
    }

    @GetMapping("/info")
    public Result<UserInfoVO> getUserInfo() {
        return Result.success(userService.getCurrentUserInfo());
    }

    @PutMapping("/profile")
    public Result<?> updateProfile(@Valid @RequestBody ProfileDTO profileDTO) {
        userService.updateProfile(profileDTO);
        return Result.success();
    }

    @PostMapping("/avatar")
    public Result<String> uploadAvatar(
            @RequestParam("file") MultipartFile file
    ) {
        return Result.success(userService.uploadAvatar(file));
    }

    @PostMapping("/change-password")
    public Result<?> changePassword(@RequestBody Map<String, String> body) {
        userService.changePassword(body.get("currentPassword"), body.get("newPassword"));
        return Result.success();
    }

    @PostMapping("/logout")
    public Result<?> logout() {
        userService.logout();
        return Result.success();
    }
}