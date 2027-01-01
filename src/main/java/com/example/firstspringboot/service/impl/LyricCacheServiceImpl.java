package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.service.LyricCacheService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** 歌词缓存故障时短暂跳过 Redis，冷却结束后仅允许一个请求探测恢复。 */
@Slf4j
@Service
public class LyricCacheServiceImpl implements LyricCacheService {

    private static final long AVAILABLE = 0L;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Resource
    private LyricProperties lyricProperties;

    private final AtomicLong retryAt = new AtomicLong(AVAILABLE);
    private final AtomicBoolean probing = new AtomicBoolean();

    @Override
    public String get(String key) {
        return execute(() -> redisTemplate.opsForValue().get(key));
    }

    @Override
    public void put(String key, String value, long timeout, TimeUnit unit) {
        execute(() -> {
            redisTemplate.opsForValue().set(key, value, timeout, unit);
            return null;
        });
    }

    @Override
    public void evict(String key) {
        execute(() -> redisTemplate.delete(key));
    }

    private <T> T execute(Supplier<T> operation) {
        long deadline = retryAt.get();
        boolean probe = deadline != AVAILABLE;
        if (probe && (System.nanoTime() - deadline < 0 || !probing.compareAndSet(false, true))) {
            return null;
        }
        try {
            T result = operation.get();
            if (probe) retryAt.compareAndSet(deadline, AVAILABLE);
            return result;
        } catch (RuntimeException e) {
            // Lettuce 的多数故障被包装成 RedisSystemException 等运行时异常，
            // 缓存只是加速层，任何 Redis 异常都降级为回源数据库，不穿透到接口。
            long delay = TimeUnit.SECONDS.toNanos(lyricProperties.getCacheRetrySeconds());
            // 仅首次故障或恢复探测失败设置截止时间，并发失败不会反复延长窗口。
            if (retryAt.compareAndSet(deadline, System.nanoTime() + delay)) {
                log.warn("歌词缓存访问失败，{}秒后重试：{}", lyricProperties.getCacheRetrySeconds(), e.toString());
            }
            return null;
        } finally {
            if (probe) probing.set(false);
        }
    }
}
