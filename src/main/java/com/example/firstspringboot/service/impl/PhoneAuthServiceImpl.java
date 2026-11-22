package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.AuthThresholds;
import com.example.firstspringboot.common.LoginRedisScripts;
import com.example.firstspringboot.common.PhoneNumbers;
import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.common.WebRequestContext;
import com.example.firstspringboot.config.CodeDeliveryProperties;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.CaptchaRequiredException;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.PhoneAuthService;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.UserInfoVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.example.firstspringboot.common.LoginRedisScripts.LOGIN_FAIL_SCRIPT;
import static com.example.firstspringboot.common.LoginRedisScripts.PHONE_BIND_VERIFY_SCRIPT;

/**
 * 手机号/短信验证码业务实现：登录发码、短信登录（首次自动注册）、手机号绑定。
 *
 * <p>安全设计：
 * <ul>
 *   <li>验证码用 {@link SecureRandom} 生成，避免弱随机可预测；</li>
 *   <li>发码受 IP/手机号双窗口限流，错码计数独立（{@code CODE_FAIL}），
 *       错满 {@link AuthThresholds#CODE_FAIL_INVALIDATE_THRESHOLD} 次作废，
 *       错满 3 次要求图形验证码；</li>
 *   <li>绑定验证码以“验证码+当前密码哈希”作为整体凭据存 Redis，
 *       换密码后旧凭据立即失效；</li>
 *   <li>开发环境无短信通道，验证码经日志模拟投递，由
 *       {@code code-delivery.log-codes} 开关控制，生产必须关闭。</li>
 * </ul>
 */
@Slf4j
@Service
public class PhoneAuthServiceImpl implements PhoneAuthService {

    private static final SecureRandom CODE_RANDOM = new SecureRandom();
    private static final String PHONE_BIND_PREFIX = "phone:bind:";

    @Resource
    private UserMapper userMapper;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private RateLimiter rateLimiter;
    @Resource
    private LoginVoBuilder loginVoBuilder;
    @Resource
    private UserInfoAssembler userInfoAssembler;
    @Resource
    private CodeDeliveryProperties codeDeliveryProperties;

    @Override
    public void sendCode(String phone, String captchaId, String captchaCode) {
        rateLimiter.check(RedisKeyConstants.IP_LIMIT + WebRequestContext.clientIp(), 20, Duration.ofSeconds(60),
                "请求过于频繁，请稍后再试");
        if (!PhoneNumbers.isValid(phone)) {
            throw new IllegalArgumentException("请输入正确的手机号");
        }
        captchaService.verify(captchaId, captchaCode);
        rateLimiter.check(RedisKeyConstants.CODE_LIMIT + phone, 1, Duration.ofSeconds(60),
                "发送过于频繁，请60秒后再试");
        rateLimiter.check(RedisKeyConstants.CODE_DAILY + phone, 10, Duration.ofHours(24),
                "今日验证码发送次数已达上限");
        // 新验证码重置旧验证码的试错计数（重发本身已被上面两层频率限制挡住）
        redisTemplate.delete(RedisKeyConstants.CODE_FAIL + phone);

        String code = String.valueOf(100000 + CODE_RANDOM.nextInt(900000));
        redisTemplate.opsForValue().set(RedisKeyConstants.LOGIN_CODE + phone, code, 5, TimeUnit.MINUTES);

        deliverCode("开发环境验证码", phone, code);
    }

    @Override
    public LoginVO phoneLogin(String phone, String code, String captchaId, String captchaCode) {
        rateLimiter.check(RedisKeyConstants.IP_LIMIT + WebRequestContext.clientIp(), 20, Duration.ofSeconds(60),
                "请求过于频繁，请稍后再试");
        if (!PhoneNumbers.isValid(phone)) {
            throw new IllegalArgumentException("请输入正确的手机号");
        }
        if (code == null || !code.matches("^\\d{6}$")) {
            throw new IllegalArgumentException("验证码格式错误");
        }

        String failKey = RedisKeyConstants.CODE_FAIL + phone;
        String fails = redisTemplate.opsForValue().get(failKey);
        if (fails != null && Integer.parseInt(fails) >= AuthThresholds.CODE_FAIL_INVALIDATE_THRESHOLD) {
            throw new BusinessException(Result.CODE_SMS_INVALID, "验证码错误次数过多已失效，请重新获取");
        }

        if (fails != null && Integer.parseInt(fails) >= AuthThresholds.CAPTCHA_REQUIRED_THRESHOLD) {
            captchaService.verify(captchaId, captchaCode);
        }
        String key = RedisKeyConstants.LOGIN_CODE + phone;
        String savedCode = redisTemplate.opsForValue().get(key);
        if (savedCode == null) {
            throw new BusinessException(Result.CODE_SMS_EXPIRED, "验证码已过期，请重新获取");
        }
        if (!savedCode.equals(code)) {
            Long count = redisTemplate.execute(
                    LOGIN_FAIL_SCRIPT,
                    Collections.singletonList(failKey),
                    String.valueOf(Duration.ofMinutes(5).toMillis())
            );

            if (count == null) {
                throw new IllegalStateException("验证码错误计数执行异常");
            }
            if (count >= AuthThresholds.CAPTCHA_REQUIRED_THRESHOLD
                    && count < AuthThresholds.CODE_FAIL_INVALIDATE_THRESHOLD) {
                throw new CaptchaRequiredException("短信验证码错误，请完成图形验证码后重试");
            }
            long remain = AuthThresholds.CODE_FAIL_INVALIDATE_THRESHOLD - count;
            throw new BusinessException(Result.CODE_SMS_INVALID, remain > 0
                    ? "验证码错误，还可尝试 " + remain + " 次"
                    : "验证码错误次数过多已失效，请重新获取");
        }
        redisTemplate.delete(key);
        redisTemplate.delete(failKey);

        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getPhone, phone)
        );
        if (user == null) {
            // 首次手机号登录自动注册
            user = new User();
            user.setUsername("phone_" + phone);
            user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            user.setNickname("用户" + phone.substring(7));
            user.setPhone(phone);
            user.setStatus(1);
            try {
                userMapper.insert(user);
            } catch (DuplicateKeyException e) {
                // 首次短信登录可能与设置页绑定同一个号码并发。
                user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
                if (user == null) throw e;
            }
        }
        redisTemplate.delete(RedisKeyConstants.LOGIN_FAIL + user.getUsername());
        return loginVoBuilder.build(user);
    }


    @Override
    public void sendPhoneBindCode(String phone, String currentPassword, String captchaId, String captchaCode) {
        User user = currentUser();
        validatePhoneBinding(user, phone);
        rateLimiter.check(PHONE_BIND_PREFIX + "password:" + user.getId(), 5, Duration.ofMinutes(15),
                "操作过于频繁，请稍后再试");
        captchaService.verify(captchaId, captchaCode);
        if (currentPassword == null || currentPassword.isBlank()
                || currentPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BusinessException("当前密码不正确");
        }
        if (userMapper.exists(new LambdaQueryWrapper<User>().eq(User::getPhone, phone))) {
            throw new BusinessException("该手机号已绑定其他账号");
        }
        rateLimiter.check(RedisKeyConstants.CODE_LIMIT + phone, 1, Duration.ofSeconds(60),
                "发送过于频繁，请60秒后再试");
        rateLimiter.check(RedisKeyConstants.CODE_DAILY + phone, 10, Duration.ofHours(24),
                "今日验证码发送次数已达上限");

        String code = String.valueOf(100000 + CODE_RANDOM.nextInt(900000));
        String key = phoneBindKey(user, phone);
        redisTemplate.delete(key + ":fail");
        redisTemplate.opsForValue().set(key, code + "|" + user.getPassword(), Duration.ofMinutes(5));
        deliverCode("开发环境绑定手机验证码", phone, code);
    }

    @Override
    public UserInfoVO bindPhone(String phone, String code) {
        User user = currentUser();
        validatePhoneBinding(user, phone);
        if (code == null || !code.matches("\\d{6}")) {
            throw new IllegalArgumentException("请输入6位短信验证码");
        }
        rateLimiter.check(PHONE_BIND_PREFIX + "verify:" + user.getId(), 20, Duration.ofMinutes(1),
                "操作过于频繁，请稍后再试");
        String key = phoneBindKey(user, phone);
        Long verified = redisTemplate.execute(PHONE_BIND_VERIFY_SCRIPT, List.of(key, key + ":fail"),
                code + "|" + user.getPassword());
        if (!Long.valueOf(1).equals(verified)) {
            throw new BusinessException(Result.CODE_SMS_INVALID, "验证码错误或已失效，请核对后重试或重新获取");
        }

        try {
            int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, user.getId())
                    .eq(User::getPassword, user.getPassword())
                    .eq(User::getStatus, 1)
                    .and(query -> query.isNull(User::getPhone).or().eq(User::getPhone, ""))
                    .set(User::getPhone, phone));
            if (updated == 0) throw new BusinessException("账号状态已变化，请重新加载设置");
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该手机号已绑定其他账号");
        }
        return userInfoAssembler.from(currentUser());
    }

    private void validatePhoneBinding(User user, String phone) {
        if (StringUtils.hasText(user.getPhone())) throw new BusinessException("当前账号已绑定手机号");
        if (!PhoneNumbers.isValid(phone)) {
            throw new IllegalArgumentException("请输入正确的手机号");
        }
    }

    private String phoneBindKey(User user, String phone) {
        return PHONE_BIND_PREFIX + "code:" + user.getId() + ":" + phone;
    }

    /**
     * 开发环境无短信通道：验证码经日志模拟投递。
     * 生产环境必须关闭 {@code code-delivery.log-codes} 或接入真实投递通道。
     */
    private void deliverCode(String scene, String phone, String code) {
        if (codeDeliveryProperties.isLogCodes()) {
            log.info("{} 手机号：{} 验证码：{}", scene, phone, code);
        }
    }

    /** 取当前登录用户实体；未登录与用户不存在分别抛对应业务异常。 */
    private User currentUser() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }
}
