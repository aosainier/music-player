package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.utils.WebRequestUtil;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.PasswordResetService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** 开发环境短信码输出日志；重置凭证仅保存在 Redis，五分钟过期且只能消费一次。 */
@Slf4j
@Service
public class PasswordResetServiceImpl implements PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> VERIFY_SCRIPT = new DefaultRedisScript<>();
    static {
        VERIFY_SCRIPT.setLocation(new ClassPathResource("lua/password-reset/verify.lua"));
        VERIFY_SCRIPT.setResultType(Long.class);
    }
    @Resource
    private UserMapper userMapper;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private RateLimiter rateLimiter;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private AuthSessionService authSessionService;

    @Override
    public void sendCode(String phone, String captchaId, String captchaCode) {
        limitIp();
        checkPhone(phone);
        captchaService.verify(captchaId, captchaCode);
        limit("phone:" + phone, 1, Duration.ofMinutes(1));
        limit("daily:" + phone, 10, Duration.ofDays(1));
        User user = findUser(phone);
        // 不存在的号码也返回相同结果，避免通过发码接口查询注册情况。
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) return;
        String code = String.valueOf(100000 + RANDOM.nextInt(900000));
        // 绑定密码版本，避免密码变化后旧申请继续生效。
        String owner = user.getId() + "|" + user.getPassword();
        redisTemplate.opsForValue().set("reset:code:" + phone, code + "|" + owner, Duration.ofMinutes(5));
        redisTemplate.delete("reset:fail:" + phone);
        log.info("开发环境找回密码验证码 手机号：{} 验证码：{}", phone, code);
    }

    @Override
    public String verifyCode(String phone, String code) {
        limitIp();
        checkPhone(phone);
        if (code == null || !code.matches("\\d{6}")) throw new IllegalArgumentException("请输入6位短信验证码");
        String token = UUID.randomUUID().toString().replace("-", "");
        Long valid = redisTemplate.execute(VERIFY_SCRIPT,
                List.of("reset:code:" + phone, "reset:fail:" + phone, "reset:grant:" + token), code);
        if (!Long.valueOf(1).equals(valid)) throw new BusinessException("验证码错误、已过期或尝试次数过多，请重新获取");
        return token;
    }

    @Override
    @Transactional
    public Long resetPassword(String resetToken, String password) {
        limitIp();
        if (resetToken == null || !resetToken.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("重置凭证无效");
        if (password == null || password.isBlank() || password.length() < 6 || password.length() > 20
                || password.getBytes(StandardCharsets.UTF_8).length > 72) throw new IllegalArgumentException("新密码须为6至20位且不超过72字节");
        String grant = redisTemplate.opsForValue().getAndDelete("reset:grant:" + resetToken);
        if (grant == null) throw new BusinessException("验证已过期或已使用，请重新验证手机号");
        String[] parts = grant.split("\\|", 2);
        if (parts.length != 2) throw new IllegalStateException("重置凭证数据异常");
        Long userId = Long.valueOf(parts[0]);
        int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId).eq(User::getPassword, parts[1]).eq(User::getStatus, 1)
                .set(User::getPassword, passwordEncoder.encode(password)));
        if (updated == 0) throw new BusinessException("账号状态或密码已变化，请重新验证");
        authSessionService.revokeAll(userId);
        return userId;
    }

    private User findUser(String phone) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
    }
    private void checkPhone(String phone) {
        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) throw new IllegalArgumentException("请输入正确的绑定手机号");
    }
    private void limitIp() {
        limit("ip:" + WebRequestUtil.clientIp(), 20, Duration.ofMinutes(1));
    }
    private void limit(String key, int count, Duration window) {
        rateLimiter.check("reset:" + key, count, window, "操作过于频繁，请稍后再试");
    }
}
