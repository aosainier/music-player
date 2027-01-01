package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.AccountRoleCache;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@NoArgsConstructor
@AllArgsConstructor
public class AccountRoleCacheImpl implements AccountRoleCache {
    private static final String KEY_PREFIX = "auth:role:";
    private static final Duration LOAD_RESERVATION = Duration.ofSeconds(5);
    private static final RedisScript<Long> PUBLISH = RedisScript.of("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then
                return 0
            end
            redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3])
            return 1
            """, Long.class);
    private static final RedisScript<Long> RELEASE = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);
    private static final RedisScript<Long> RELEASE_AFTER_COMMIT = RedisScript.of("""
            local current = redis.call('GET', KEYS[1])
            if current and (current == ARGV[1] or string.sub(current, 1, 2) ~= 'w:') then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    @Resource
    private UserMapper userMapper;

    @Resource(name = "redisTemplate")
    private RedisTemplate<String, String> redisTemplate;

    @Value("${auth.role-cache.enabled:false}")
    private boolean enabled;

    @Value("${auth.role-cache.ttl-seconds:30}")
    private long ttlSeconds;

    @PostConstruct
    void validateTtl() {
        if (ttlSeconds < 1 || ttlSeconds > 120) {
            throw new IllegalArgumentException("角色缓存 TTL 须在 1 至 120 秒之间");
        }
    }

    @Override
    public UserRole resolve(Long userId, boolean forceFresh) {
        if (!enabled || forceFresh) {
            return userMapper.selectActiveRole(userId);
        }

        String key = KEY_PREFIX + userId;
        String reservation = null;
        UserRole cached = null;
        try {
            String existing = redisTemplate.opsForValue().get(key);
            if (existing == null) {
                String marker = "l:" + UUID.randomUUID();
                if (Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, marker, LOAD_RESERVATION))) {
                    reservation = marker;
                }
            } else {
                cached = switch (existing) {
                    case "USER" -> UserRole.USER;
                    case "CREATOR" -> UserRole.CREATOR;
                    case "ADMIN" -> UserRole.ADMIN;
                    default -> null;
                };
            }
        } catch (DataAccessException e) {
            log.debug("角色缓存读取失败，回源数据库", e);
        }
        if (cached != null) {
            return cached;
        }

        UserRole role = userMapper.selectActiveRole(userId);
        if (reservation != null) {
            if (role == null) {
                release(key, reservation);
            } else {
                try {
                    redisTemplate.execute(PUBLISH, List.of(key), reservation, role.name(), Long.toString(ttlSeconds));
                } catch (DataAccessException e) {
                    log.debug("角色缓存写入失败", e);
                }
            }
        }
        return role;
    }

    /** 调用方须先锁定账号行，再修改其角色或状态。 */
    @Override
    public void fenceUntilTransactionEnds(Long userId) {
        if (!enabled) {
            return;
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("角色变更须在事务内执行");
        }
        String key = KEY_PREFIX + userId;
        String marker = "w:" + UUID.randomUUID();
        // 写标记会覆盖旧角色及在途的加载标记。在数据库事务结束前，该账号统一回源读取。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    release(key, marker, RELEASE_AFTER_COMMIT);
                } else if (status == STATUS_ROLLED_BACK) {
                    release(key, marker);
                }
            }
        });
        try {
            // 标记不设过期时间，避免长事务或 Redis 暂时不可用期间重新缓存旧权限。
            redisTemplate.opsForValue().set(key, marker);
        } catch (DataAccessException e) {
            log.warn("角色缓存写入事务标记失败，账号变更已中止，账号 {}", userId, e);
            throw new BusinessException("权限服务暂不可用，请稍后重试");
        }
    }

    private void release(String key, String marker) {
        release(key, marker, RELEASE);
    }

    private void release(String key, String marker, RedisScript<Long> script) {
        try {
            redisTemplate.execute(script, List.of(key), marker);
        } catch (DataAccessException e) {
            // 保留标记时该账号继续回源数据库。只删除本次写入的标记，避免影响并发事务。
            log.warn("角色缓存标记清理失败，账号将回源数据库，键 {}", key);
        }
    }
}
