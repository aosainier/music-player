package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.config.JwtProperties;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.entity.UserSession;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.mapper.UserSessionMapper;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.utils.JwtUtil;
import com.example.firstspringboot.vo.RefreshTokenVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 数据库是认证状态的唯一依据，Redis 只做短 TTL 读加速：缓存只放行不否决，故障时全部回源数据库。 */
@Slf4j
@Service
public class AuthSessionServiceImpl implements AuthSessionService {

    /** 缓存 TTL 上限（秒），实际取 min(该值, access 剩余寿命)。 */
    private static final long CACHE_TTL_SECONDS = 120;

    private static final ObjectMapper CACHE_JSON = new ObjectMapper();

    @Resource
    private UserMapper userMapper;

    @Resource
    private UserSessionMapper userSessionMapper;

    @Resource
    private JwtUtil jwtUtil;

    @Resource
    private JwtProperties jwtProperties;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    private Clock clock = Clock.systemUTC();

    @Override
    @Transactional
    public RefreshTokenVO start(User verifiedUser) {
        User current = userMapper.selectForSessionUpdate(verifiedUser.getId());
        ensureActive(current);
        // 密码验证到签发之间可能发生密码重置或手机号变更。
        if (!Objects.equals(current.getPassword(), verifiedUser.getPassword())
                || !Objects.equals(current.getPhone(), verifiedUser.getPhone())) {
            throw new UnauthorizedException("账号凭据已变化，请重新登录");
        }
        UserSession session = new UserSession(); //session:userid,familyid,凭据版本, 签发时间,accessjti,refreshjti,access过期时间,refresh过期时间
        session.setUserId(current.getId());
        session.setFamily(newId());
        session.setCredentialVersion(credentialVersion(current));
        rotate(session);
        // 锁定账号后再操作会话行，所有建立、刷新、撤销使用相同锁顺序。
        userSessionMapper.deleteById(current.getId());
        userSessionMapper.insert(session);
        cacheAfterCommit(session, current); //family,accessjti,凭据版本,用户状态，access的过期时间
        return tokens(session);
    }

    @Override
    public Long authenticate(String token) {
        Claims claims = readClaims(token, "access");
        Long userId = userId(claims);
        // 快路径只放行不否决：缓存未命中或对不上号，一律回源数据库判定。
        if (allowByCache(userId, claims)) {
            return userId;
        }
        UserSession session = userSessionMapper.selectById(userId);
        User user = userMapper.selectById(userId);
        ensureActive(user);
        if (!matchesSession(session, user, claims)
                || !Objects.equals(session.getAccessJti(), claims.getId())
                || session.getAccessExpiresAt() <= clock.millis()) {
            throw new UnauthorizedException("登录已过期，请重新登录");
        }
        return userId;
    }

    // 重放导致的撤销也必须提交，不能随业务异常回滚。
    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RefreshTokenVO refresh(String token) {
        Claims claims = readClaims(token, "refresh");
        Long userId = userId(claims);
        User user = userMapper.selectForSessionUpdate(userId);
        ensureActive(user);
        UserSession session = userSessionMapper.selectById(userId);
        if (!matchesSession(session, user, claims)
                || session.getRefreshExpiresAt() <= clock.millis()) {
            throw new UnauthorizedException("登录已过期，请重新登录");
        }

        if (Objects.equals(claims.getId(), session.getRefreshJti())) {
            session.setPreviousRefreshJti(session.getRefreshJti());
            session.setPreviousValidUntil(Math.addExact(clock.millis(), TimeUnit.SECONDS.toMillis(jwtProperties.getRefreshGraceSeconds())));
            rotate(session);
            userSessionMapper.updateById(session);
            cacheAfterCommit(session, user);
            return tokens(session);
        }
        if (Objects.equals(claims.getId(), session.getPreviousRefreshJti())
                && session.getPreviousValidUntil() != null
                && clock.millis() < session.getPreviousValidUntil()) {
            // 并发刷新或响应丢失后的重试直接返回当前代，不继续推进状态机。
            cacheAfterCommit(session, user);
            return tokens(session);
        }

        userSessionMapper.deleteById(userId);
        evictAfterCommit(userId);
        throw new UnauthorizedException("登录状态异常，请重新登录");
    }

    @Override
    @Transactional
    public void logout(Long userId, String accessToken) {
        Claims claims = readClaims(accessToken, "access");
        if (!userId.equals(userId(claims))) throw new UnauthorizedException("登录状态异常");
        userMapper.selectForSessionUpdate(userId);
        UserSession session = userSessionMapper.selectById(userId);
        // 旧请求迟到时不能撤销另一端刚刚建立的新会话。
        if (session != null && Objects.equals(session.getFamily(), claims.get("family", String.class))) {
            userSessionMapper.deleteById(userId);
            evictAfterCommit(userId);
        }
    }

    /** 修改密码的事务在更新账号后调用，与建立会话共用账号行锁。 */
    @Override
    @Transactional
    public void revokeAll(Long userId) {
        userMapper.selectForSessionUpdate(userId);
        userSessionMapper.deleteById(userId);
        evictAfterCommit(userId);
    }

    /**
     * 命中且完全匹配才放行；未命中、代际对不上、内容解析失败或 Redis 异常一律返回 false
     * 回源数据库，缓存绝不据此拒绝请求。
     */
    private boolean allowByCache(Long userId, Claims claims) {
        String json;
        try {
            json = redisTemplate.opsForValue().get(RedisKeyConstants.SESSION_CACHE + userId);
        } catch (Exception e) {
            log.warn("会话缓存读取失败，回源数据库判定：{}", e.toString());
            return false;
        }
        if (json == null) {
            return false;
        }
        SessionSnapshot cached;
        try {
            cached = CACHE_JSON.readValue(json, SessionSnapshot.class);
        } catch (JsonProcessingException e) {
            log.warn("会话缓存内容无法解析，回源数据库判定：{}", e.toString());
            return false;
        }
        return Integer.valueOf(1).equals(cached.getUserStatus())
                && cached.getAccessExpiresAt() != null
                && cached.getAccessExpiresAt() > clock.millis()
                && Objects.equals(cached.getFamily(), claims.get("family", String.class))
                && Objects.equals(cached.getAccessJti(), claims.getId());
    }

    /** 事务提交后 best-effort 覆盖缓存；无事务上下文（单测直连）时立即执行。 */
    private void cacheAfterCommit(UserSession session, User user) {
        SessionSnapshot snapshot = new SessionSnapshot();
        snapshot.setFamily(session.getFamily());
        snapshot.setAccessJti(session.getAccessJti());
        snapshot.setCredentialVersion(session.getCredentialVersion());
        snapshot.setUserStatus(user.getStatus());
        snapshot.setAccessExpiresAt(session.getAccessExpiresAt());
        afterCommit(() -> writeCache(session.getUserId(), snapshot));
    }

    private void writeCache(Long userId, SessionSnapshot snapshot) {
        long remainingMillis = snapshot.getAccessExpiresAt() - clock.millis();
        if (remainingMillis <= 0) {
            return;
        }
        // TTL 取 min(120 秒, access 剩余寿命)，向上取整避免秒级截断造成缓存早夭。
        long ttlSeconds = Math.min(CACHE_TTL_SECONDS, (remainingMillis + 999) / 1000);
        try {
            redisTemplate.opsForValue().set(RedisKeyConstants.SESSION_CACHE + userId,
                    CACHE_JSON.writeValueAsString(snapshot), ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("会话缓存写入失败（不影响主流程）：{}", e.toString());
        }
    }

    private void evictAfterCommit(Long userId) {
        afterCommit(() -> {
            try {
                redisTemplate.delete(RedisKeyConstants.SESSION_CACHE + userId);
            } catch (Exception e) {
                log.warn("会话缓存删除失败（不影响主流程）：{}", e.toString());
            }
        });
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /** session:cache:{userId} 的 JSON 快照。字段名即存储格式，改名等于作废全部旧缓存。 */
    @Data
    static class SessionSnapshot {
        private String family;
        private String accessJti;
        private String credentialVersion;
        private Integer userStatus;
        private Long accessExpiresAt;
    }

    private void rotate(UserSession session) {
        long now = clock.millis();
        session.setIssuedAt(now);
        session.setAccessJti(newId());
        session.setRefreshJti(newId());
        session.setAccessExpiresAt(Math.addExact(now, TimeUnit.MINUTES.toMillis(jwtProperties.getAccessMinutes())));
        session.setRefreshExpiresAt(Math.addExact(now, TimeUnit.DAYS.toMillis(jwtProperties.getRefreshDays())));
    }

    private RefreshTokenVO tokens(UserSession session) {
        RefreshTokenVO result = new RefreshTokenVO();
        result.setAccessToken(jwtUtil.createSessionToken(session.getUserId(), "access", session.getFamily(),
                session.getAccessJti(), session.getIssuedAt(), session.getAccessExpiresAt()));
        result.setRefreshToken(jwtUtil.createSessionToken(session.getUserId(), "refresh", session.getFamily(),
                session.getRefreshJti(), session.getIssuedAt(), session.getRefreshExpiresAt()));
        return result;
    }

    private Claims readClaims(String token, String type) {
        if (token == null || token.isBlank()) throw new UnauthorizedException("登录凭证缺失");
        try {
            Claims claims = jwtUtil.parseClaims(token);
            if (!type.equals(claims.get("type", String.class)) || claims.getId() == null
                    || claims.get("family", String.class) == null) {
                throw new UnauthorizedException("登录凭证无效，请重新登录");
            }
            return claims;
        } catch (JwtException | IllegalArgumentException e) {
            throw new UnauthorizedException("登录凭证无效或已过期，请重新登录");
        }
    }

    private Long userId(Claims claims) {
        try {
            return Long.valueOf(String.valueOf(claims.get("userId")));
        } catch (NumberFormatException e) {
            throw new UnauthorizedException("登录凭证无效");
        }
    }

    private boolean matchesSession(UserSession session, User user, Claims claims) {
        return session != null
                && Objects.equals(session.getFamily(), claims.get("family", String.class))
                && Objects.equals(session.getCredentialVersion(), credentialVersion(user));
    }

    private void ensureActive(User user) {
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new UnauthorizedException("账号状态不可用");
        }
    }

    private String credentialVersion(User user) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(user.getPassword().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
