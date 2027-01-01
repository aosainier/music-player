package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.EmailBindConfirmDTO;
import com.example.firstspringboot.dto.EmailBindRequestDTO;
import com.example.firstspringboot.dto.ProfileDTO;
import com.example.firstspringboot.service.EmailBindService;
import com.example.firstspringboot.service.PhoneAuthService;
import com.example.firstspringboot.service.UserService;
import com.example.firstspringboot.vo.EmailBindRequestVO;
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

    @Resource
    private PhoneAuthService phoneAuthService;

    @Resource
    private EmailBindService emailBindService;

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

    @PostMapping("/email-bind/request")
    public Result<EmailBindRequestVO> requestEmailBind(@RequestBody EmailBindRequestDTO body) {
        String requestId = emailBindService.request(body.getCurrentPassword(), body.getEmail());
        EmailBindRequestVO vo = new EmailBindRequestVO();
        vo.setRequestId(requestId);
        vo.setExpiresInSeconds(300);
        return Result.success(vo);
    }

    @PostMapping("/email-bind/confirm")
    public Result<?> confirmEmailBind(@RequestBody EmailBindConfirmDTO body) {
        emailBindService.confirm(body.getRequestId(), body.getCode());
        return Result.success();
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

}
