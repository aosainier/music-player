package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.common.WebRequestContext;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.CaptchaRequiredException;
import com.example.firstspringboot.service.CaptchaService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import com.wf.captcha.SpecCaptcha;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 基于 easy-captcha + Redis 的图形验证码：一次性使用，120 秒有效
 */
@Slf4j
@Service
public class CaptchaServiceImpl implements CaptchaService {

    private static final long TTL_SECONDS = 120;

    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private RateLimiter rateLimiter;

    @Override
    public Map<String, String> generate(String previousCaptchaId) {
        rateLimiter.check("captcha:ip:" + WebRequestContext.clientIp(), 20, Duration.ofSeconds(60),
                "图形验证码获取过于频繁，请稍后再试");
        SpecCaptcha captcha = new SpecCaptcha(130, 48, 4);
        String code = captcha.text();
        String captchaId = UUID.randomUUID().toString().replace("-", "");
        redisTemplate.opsForValue().set(
                RedisKeyConstants.CAPTCHA + captchaId, code.toLowerCase(), TTL_SECONDS, TimeUnit.SECONDS);
        Map<String, String> result = Map.of(
                "captchaId", captchaId,
                "image", captcha.toBase64()
        );
        // 只接受本服务生成的 ID 格式，避免拼接任意 Redis key。
        if (previousCaptchaId != null && previousCaptchaId.matches("[a-f0-9]{32}")) {
            redisTemplate.delete(RedisKeyConstants.CAPTCHA + previousCaptchaId);
        }
        return result;
    }

    @Override
    public void verify(String captchaId, String captchaCode) {
        if (!StringUtils.hasText(captchaId) || !StringUtils.hasText(captchaCode)) {
            throw new CaptchaRequiredException("请填写图形验证码");
        }
        String key = RedisKeyConstants.CAPTCHA + captchaId;
        String stored = redisTemplate.opsForValue().getAndDelete(key);
        // 一次性：无论对错立即作废，防重放

        if (stored == null || !stored.equals(captchaCode.trim().toLowerCase())) {
            throw new BusinessException(Result.CODE_CAPTCHA_INVALID, "图形验证码错误或已过期");
        }
    }
}
