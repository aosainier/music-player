package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.ProfileDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.RefreshTokenVO;
import com.example.firstspringboot.vo.UserInfoVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 密码账号域：注册、密码登录、资料/头像、改密、登出与刷新入口。
 * 手机号/短信相关业务见 {@link PhoneAuthService}。
 */
public interface UserService {

    void register(RegisterDTO registerDTO);

    LoginVO login(LoginDTO loginDTO);

    UserInfoVO getCurrentUserInfo();

    void updateProfile(ProfileDTO profileDTO);

    String uploadAvatar(MultipartFile file);

    void logout();

    void changePassword(String currentPassword, String newPassword);

    RefreshTokenVO refreshAccessToken(String refreshToken);
}
