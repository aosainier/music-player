package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.ProfileDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.UserInfoVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 密码账号域：注册、密码登录、资料/头像、改密和登出。
 * 会话刷新见 {@link AuthSessionService}，手机号和短信业务见 {@link PhoneAuthService}。
 */
public interface UserService {

    void register(RegisterDTO registerDTO);

    LoginVO login(LoginDTO loginDTO);

    UserInfoVO getCurrentUserInfo();

    void updateProfile(ProfileDTO profileDTO);

    String uploadAvatar(MultipartFile file);

    void logout();

    void changePassword(String currentPassword, String newPassword);
}
