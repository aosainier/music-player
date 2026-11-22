package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.config.CodeDeliveryProperties;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.EmailBindService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 个人项目开发演示：验证码只输出日志，不证明真实邮箱控制权。 */
@Slf4j
@Service
public class EmailBindServiceImpl implements EmailBindService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>();
    private static final DefaultRedisScript<Long> CREATE = new DefaultRedisScript<>();

    static {
        CONSUME.setLocation(new ClassPathResource("lua/email-bind/consume.lua"));
        CONSUME.setResultType(Long.class);
        CREATE.setLocation(new ClassPathResource("lua/email-bind/create.lua"));
        CREATE.setResultType(Long.class);
    }

    @Resource
    private UserMapper userMapper;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private RateLimiter rateLimiter;
    @Resource
    private CodeDeliveryProperties codeDeliveryProperties;

    @Override
    public String request(String password, String inputEmail) {
        User user = currentUser();
        ensureUnbound(user);
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("请输入当前密码");
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("当前密码不能超过72字节（UTF-8编码）");
        }
        String email = validateEmail(inputEmail);
        //sliding:v1:email-bind:password:userid
        limit("password:" + user.getId(), 5, Duration.ofMinutes(15), "操作过于频繁，请15分钟后再试");
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("当前密码错误，或该账号尚未设置可用密码");
        }
        //发送用户 60 秒内只能发 1 次（防止连点/刷接口）
        //sliding:v1:email-bind:send:user:{userId}
        limit("send:user:" + user.getId(), 1, Duration.ofSeconds(60), "请60秒后再发送");
        //发送用户 24 小时内最多发 10 次（每日总配额）
        //sliding:v1:email-bind:daily:user:{userId}
        limit("daily:user:" + user.getId(), 10, Duration.ofHours(24), "今日发送次数已达上限");
        //目标邮箱（收件人）在 1 小时内最多被发送 5 次（注意这里是按「收件邮箱」做限流，不是按发送人）
        //sliding:v1:email-bind:send:email:{邮箱的SHA256摘要}
        limit("send:email:" + digest(email.toLowerCase(Locale.ROOT)), 5,
                Duration.ofHours(1), "目标邮箱接收次数过多，请稍后再试");
        String requestId = UUID.randomUUID().toString();
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String key = key(user.getId());
        // 重发替换旧申请；Redis只保存验证码摘要。明文仅供开发时查看控制台。
        Long created = redisTemplate.execute(CREATE, Collections.singletonList(key),
                requestId, email, digest(requestId + ":" + code), user.getPassword());
        if (created == null || created != 1L) {
            throw new IllegalStateException("创建邮箱绑定申请失败");
        }
        // 验证码经日志模拟投递：公开部署必须关闭 code-delivery.log-codes 或接入真实投递通道。
        if (codeDeliveryProperties.isLogCodes()) {
            log.info("[开发模拟邮箱绑定] userId={} requestId={} code={}（5分钟有效）",
                    user.getId(), requestId, code);
        }
        return requestId;
    }

    @Override
    public void confirm(String requestId, String code) {
        User user = currentUser();
        ensureUnbound(user);
        if (requestId == null || !requestId.matches("[a-f0-9-]{36}")
                || code == null || !code.matches("[0-9]{6}")) {
            throw new IllegalArgumentException("请提交有效申请和6位验证码");
        }
        String key = key(user.getId());
        Map<Object, Object> state = redisTemplate.opsForHash().entries(key);
        if (!requestId.equals(state.get("requestId"))) {
            throw new BusinessException("申请已失效，请重新申请");
        }
        String originalPassword = (String) state.get("passwordHash");
        if (!user.getPassword().equals(originalPassword)) {
            throw new BusinessException("密码已变更，请重新申请");
        }
        Long result = redisTemplate.execute(CONSUME, Collections.singletonList(key),
                requestId, digest(requestId + ":" + code));
        if (result == null || result != 1L) {
            throw new BusinessException("验证码错误或申请已失效，请重试或重新申请");
        }
        // 条件更新防止两个不同申请并发覆盖邮箱；同时再检查状态、密码。
        int changed = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId()).eq(User::getStatus, 1)
                .eq(User::getPassword, originalPassword)
                .and(w -> w.isNull(User::getEmail).or().eq(User::getEmail, ""))
                .set(User::getEmail, (String) state.get("email")));
        if (changed != 1) {
            throw new BusinessException("账号状态已变化，申请已消费，请重新申请");
        }
    }

    private User currentUser() {
        Long id = LoginUserContext.getUserId();
        User user = id == null ? null : userMapper.selectById(id);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new UnauthorizedException("登录状态不可用");
        }
        return user;
    }

    private void ensureUnbound(User user) {
        if (user.getEmail() != null && !user.getEmail().isEmpty()) {
            throw new BusinessException("账号已有邮箱，本入口只支持首次绑定");
        }
    }

    private String validateEmail(String input) {
        String email = input == null ? "" : input.trim();
        if (email.isEmpty() || email.length() > 100 || email.contains("\r") || email.contains("\n")) {
            throw new IllegalArgumentException("请输入有效邮箱（最多100个字符）");
        }
        // 常见ASCII邮箱格式校验，仅用于开发演示，不判断真实可投递性。
        if (!email.matches("[A-Za-z0-9_+%-]+(?:\\.[A-Za-z0-9_+%-]+)*@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+")) {
            throw new IllegalArgumentException("请输入有效邮箱地址");
        }
        return email;
    }

    private void limit(String suffix, int max, Duration window, String message) {
        rateLimiter.check("email-bind:" + suffix, max, window, message);
    }

    private static String key(Long id) {
        return "email-bind:request:" + id;
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
