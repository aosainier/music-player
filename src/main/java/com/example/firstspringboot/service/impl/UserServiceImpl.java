package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.AuthThresholds;
import com.example.firstspringboot.common.LoginRedisScripts;
import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.common.WebRequestContext;
import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.ProfileDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.CaptchaRequiredException;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.UserService;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.vo.FileUploadVO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.RefreshTokenVO;
import com.example.firstspringboot.vo.UserInfoVO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static com.example.firstspringboot.common.LoginRedisScripts.LOGIN_FAIL_CHECK_SCRIPT;
import static com.example.firstspringboot.common.LoginRedisScripts.LOGIN_FAIL_SCRIPT;
import static com.example.firstspringboot.common.LoginRedisScripts.LOGIN_SOURCE_COOLDOWN_SCRIPT;

/**
 * 密码账号业务实现：注册、密码登录、资料与头像、改密、登出、刷新入口。
 *
 * <p>手机号/短信相关业务已拆至 {@link PhoneAuthServiceImpl}；会话令牌轮换
 * 在 {@link AuthSessionService}。本类只保留与“用户名+密码账号”直接相关的域。
 *
 * <p>登录风控：来源冷却独立于账号风险（换来源仍需通过账号级图形验证码），
 * 失败计数原子递增、首次失败起算固定窗口，防止逐步试探刷新计时。
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    @Resource
    private UserMapper userMapper;
    @Resource
    private AvatarStorage avatarStorage;

    @Autowired(required = false)
    private ObjectProvider<StorageService> storageServiceProvider;

    @Autowired(required = false)
    private ObjectProvider<FileUploadRecordService> fileUploadRecordServiceProvider;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private AuthSessionService authSessionService;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private RateLimiter rateLimiter;
    @Resource
    private LoginVoBuilder loginVoBuilder;
    @Resource
    private UserInfoAssembler userInfoAssembler;

    /**
     * 不存在的账号也执行密码比对，减少明显的计算耗时差异
     */
    private String dummyPasswordHash;

    @PostConstruct
    private void initDummyPasswordHash() {
        dummyPasswordHash =
                passwordEncoder.encode("dummy-login-placeholder");
    }

    @Override
    public void register(RegisterDTO registerDTO) {
        rateLimiter.check(RedisKeyConstants.IP_LIMIT + WebRequestContext.clientIp(), 20, Duration.ofSeconds(60),
                "请求过于频繁，请稍后再试");
        captchaService.verify(registerDTO.getCaptchaId(), registerDTO.getCaptchaCode());
        User exist = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, registerDTO.getUsername())
        );
        if (exist != null) {
            throw new BusinessException("用户名已经存在");
        }

        User user = new User();
        user.setUsername(registerDTO.getUsername());
        user.setPassword(passwordEncoder.encode(registerDTO.getPassword()));
        user.setNickname(registerDTO.getUsername());
        user.setStatus(1);
        userMapper.insert(user);
    }

    @Override
    public LoginVO login(LoginDTO loginDTO) {
        rateLimiter.check(RedisKeyConstants.IP_LIMIT + WebRequestContext.clientIp(), 20, Duration.ofSeconds(60),
                "请求过于频繁，请稍后再试");
        String username = loginDTO.getUsername();
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("请输入用户名");
        }
        // 来源冷却独立于账号风险，换来源仍需通过账号级图形验证码。
        String sourceKey = RedisKeyConstants.LOGIN_SOURCE + DigestUtils.md5DigestAsHex(
                (username + "\0" + WebRequestContext.clientIp()).getBytes(StandardCharsets.UTF_8));
        Long remaining = redisTemplate.execute(LOGIN_SOURCE_COOLDOWN_SCRIPT,
                List.of(sourceKey), "check");
        if (remaining == null) throw new IllegalStateException("登录来源状态检查异常");
        if (remaining > 0) {
            throw new BusinessException("此来源尝试过于频繁，请" + remaining + "秒后重试");
        }

        // 来源未处于冷却期时，读取账号累计失败次数，判断本次是否需要图形验证码。
        String failKey = RedisKeyConstants.LOGIN_FAIL + username;
        Long fails = redisTemplate.execute(
                LOGIN_FAIL_CHECK_SCRIPT,
                Collections.singletonList(failKey)
        );

        if (fails == null) {
            throw new IllegalStateException("登录失败状态检查异常");
        }

        if (fails == -1L) {
            log.warn("已清理无过期时间的登录失败计数");
        }

        if (fails >= AuthThresholds.CAPTCHA_REQUIRED_THRESHOLD) {
            captchaService.verify(loginDTO.getCaptchaId(), loginDTO.getCaptchaCode());
        }
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username)
        );
        String hashToCheck = user != null
                ? user.getPassword()
                : dummyPasswordHash;

        boolean passwordMatches =
                passwordEncoder.matches(loginDTO.getPassword(), hashToCheck);

        if (user == null || !passwordMatches) {
            // 原子计数 + 首次失败起算 15 分钟窗口
            Long count = redisTemplate.execute(
                    LOGIN_FAIL_SCRIPT,
                    Collections.singletonList(failKey),
                    String.valueOf(Duration.ofMinutes(15).toMillis())
            );

            if (count == null) {
                throw new IllegalStateException("登录失败计数执行异常");
            }

            Long cooldown = redisTemplate.execute(LOGIN_SOURCE_COOLDOWN_SCRIPT,
                    List.of(sourceKey), "fail",
                    String.valueOf(AuthThresholds.SOURCE_FAIL_COOLDOWN_THRESHOLD));
            if (cooldown == null) throw new IllegalStateException("登录来源失败计数异常");
            if (cooldown > 0) {
                throw new CaptchaRequiredException(
                        "此来源尝试过于频繁，请" + cooldown + "秒后完成图形验证码重试");
            }

            if (count >= AuthThresholds.CAPTCHA_REQUIRED_THRESHOLD) {
                throw new CaptchaRequiredException("用户名或密码错误，请完成图形验证码后重试");
            }
            throw new BusinessException(Result.CODE_PASSWORD_INVALID, "用户名或密码错误");
        }
        // 本人成功只清理自己的来源状态，账号风险按原窗口自然过期。
        redisTemplate.delete(sourceKey);
        return loginVoBuilder.build(user);
    }

    @Override
    public UserInfoVO getCurrentUserInfo() {
        return userInfoAssembler.from(getCurrentUser());
    }

    @Override
    public void updateProfile(ProfileDTO profileDTO) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (Stream.of("nickname", "signature", "gender", "birthday", "province", "city", "avatar")
                .noneMatch(profileDTO::hasField)) return;
        boolean changesAvatar = profileDTO.hasField("avatar");
        String avatarUrl = profileDTO.getAvatar();
        synchronized (avatarStorage) {
            if (changesAvatar) {
                avatarStorage.requireAvailable(avatarUrl);
            }
            userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, userId)
                    .set(profileDTO.hasField("nickname"), User::getNickname, profileDTO.getNickname())
                    .set(profileDTO.hasField("signature"), User::getSignature, profileDTO.getSignature())
                    .set(profileDTO.hasField("gender"), User::getGender, profileDTO.getGender())
                    .set(profileDTO.hasField("birthday"), User::getBirthday, profileDTO.getBirthday())
                    .set(profileDTO.hasField("province"), User::getProvince, profileDTO.getProvince())
                    .set(profileDTO.hasField("city"), User::getCity, profileDTO.getCity())
                    .set(changesAvatar, User::getAvatar, avatarUrl)
            );
            if (changesAvatar) {
                avatarStorage.markReferenced(avatarUrl);
            }
        }
    }

    @Override
    public String uploadAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择头像");
        }
        if (file.getContentType() == null || !file.getContentType().startsWith("image/")) {
            throw new IllegalArgumentException("只能上传图片");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("图片不能超过5MB");
        }

        User user = getCurrentUser();
        StorageService storageService = storageServiceProvider == null ? null : storageServiceProvider.getIfAvailable();
        if (storageService != null) {
            FileUploadVO uploaded = storageService.uploadImage(file, ImageCategory.AVATAR);
            int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, user.getId())
                    .set(User::getAvatar, uploaded.url()));
            if (updated == 0) {
                throw new BusinessException("用户不存在");
            }
            FileUploadRecordService recordService = fileUploadRecordServiceProvider == null
                    ? null : fileUploadRecordServiceProvider.getIfAvailable();
            if (recordService != null) {
                recordService.recordImageUpload(
                        user.getId(), ImageCategory.AVATAR, uploaded, FileUploadStatus.BOUND, user.getId());
            }
            return uploaded.url();
        }

        synchronized (avatarStorage) {
            try {
                return avatarStorage.save(user, file);
            } catch (IOException e) {
                throw new IllegalStateException("头像上传失败", e);
            }
        }
    }

    /** 验证当前密码后修改；旧密码条件更新防止并发覆盖，成功后撤销旧会话。 */
    @Override
    @Transactional
    public void changePassword(String currentPassword, String newPassword) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (currentPassword == null || currentPassword.isBlank()
                || currentPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("请输入有效的当前密码");
        }
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 6 || newPassword.length() > 20
                || newPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("新密码须为6至20位且不超过72字节");
        }
        rateLimiter.check("password:change:" + userId, 5, Duration.ofMinutes(15), "操作过于频繁，请稍后再试");
        User user = getCurrentUser();
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BusinessException("当前密码不正确");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("新密码不能与当前密码相同");
        }
        int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId).eq(User::getPassword, user.getPassword())
                .set(User::getPassword, passwordEncoder.encode(newPassword)));
        if (updated == 0) throw new BusinessException("密码状态已变化，请重新登录后再试");
        authSessionService.revokeAll(userId);
    }

    @Override
    public void logout() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        String authorization = attributes.getRequest().getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new UnauthorizedException("登录凭证缺失");
        }
        authSessionService.logout(userId, authorization.substring(7));
    }

    @Override
    public RefreshTokenVO refreshAccessToken(String refreshToken) {
        return authSessionService.refresh(refreshToken);
    }

    /**
     * 获取当前登录用户，不存在则抛异常
     */
    private User getCurrentUser() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }
}
