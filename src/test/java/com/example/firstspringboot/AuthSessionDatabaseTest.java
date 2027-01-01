package com.example.firstspringboot;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.firstspringboot.config.JwtProperties;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.mapper.UserSessionMapper;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.impl.AuthSessionServiceImpl;
import com.example.firstspringboot.utils.JwtUtil;
import com.example.firstspringboot.vo.RefreshTokenVO;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.Resource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 显式启用后仅连接本机 music 库，创建并清理随机临时账号。 */
@SpringJUnitConfig(classes = AuthSessionDatabaseTest.TestConfig.class,
        initializers = ConfigDataApplicationContextInitializer.class)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL_AUTH_TEST", matches = "true")
class AuthSessionDatabaseTest {

    private static final int CONCURRENT_REQUESTS = 2;
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final int GRACE_EXPIRED_SECONDS = 31;

    @Resource
    private AuthSessionService service;
    @Resource
    private UserMapper users;
    @Resource
    private JdbcTemplate jdbc;
    private User user;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "clock", Clock.systemUTC());
        user = new User();
        user.setUsername("qa_session_" + UUID.randomUUID().toString().replace("-", ""));
        user.setPassword("test-only-password-hash");
        user.setStatus(1);
        users.insert(user);
    }

    @AfterEach
    void cleanup() {
        if (user != null && user.getId() != null) {
            jdbc.update("DELETE FROM user_session WHERE user_id = ?", user.getId());
            users.deleteById(user.getId());
        }
        ReflectionTestUtils.setField(service, "clock", Clock.systemUTC());
    }

    @Test
    void databaseSerializesConcurrentRefreshAndCommitsReplayRevocation() throws Exception {
        RefreshTokenVO original = service.start(user);
        CyclicBarrier barrier = new CyclicBarrier(CONCURRENT_REQUESTS);
        ExecutorService workers = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        RefreshTokenVO current;
        try {
            Future<RefreshTokenVO> first = workers.submit(() -> {
                barrier.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return service.refresh(original.getRefreshToken());
            });
            Future<RefreshTokenVO> second = workers.submit(() -> {
                barrier.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return service.refresh(original.getRefreshToken());
            });
            current = first.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            RefreshTokenVO concurrent = second.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertEquals(current.getAccessToken(), concurrent.getAccessToken());
            assertEquals(current.getRefreshToken(), concurrent.getRefreshToken());
        } finally {
            workers.shutdownNow();
        }
        assertEquals(user.getId(), service.authenticate(current.getAccessToken()));

        ReflectionTestUtils.setField(service, "clock",
                Clock.offset(Clock.systemUTC(), Duration.ofSeconds(GRACE_EXPIRED_SECONDS)));
        assertThrows(UnauthorizedException.class, () -> service.refresh(original.getRefreshToken()));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_session WHERE user_id = ?", Integer.class, user.getId()));
    }

    @Test
    void lateLogoutCannotDeleteReplacementLogin() {
        RefreshTokenVO old = service.start(user);
        RefreshTokenVO current = service.start(user);
        service.logout(user.getId(), old.getAccessToken());
        assertEquals(user.getId(), service.authenticate(current.getAccessToken()));
        service.logout(user.getId(), current.getAccessToken());
        assertThrows(UnauthorizedException.class, () -> service.authenticate(current.getAccessToken()));
    }

    @Configuration
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = {UserMapper.class, UserSessionMapper.class})
    static class TestConfig {

        @Bean
        DataSource dataSource(Environment environment) {
            String url = environment.getRequiredProperty("spring.datasource.url");
            int port = environment.getProperty("AUTH_TEST_MYSQL_PORT", Integer.class, 3306);
            String localTestUrl = "jdbc:mysql://localhost:" + port + "/music?";
            if (port < 1 || port > 65535 || !url.startsWith(localTestUrl)) {
                throw new IllegalStateException("数据库回归测试仅允许连接本机 music 库");
            }
            return new DriverManagerDataSource(url,
                    environment.getRequiredProperty("spring.datasource.username"),
                    environment.getRequiredProperty("spring.datasource.password"));
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource source) {
            return new JdbcTemplate(source);
        }

        @Bean
        JwtProperties jwtProperties() {
            JwtProperties properties = new JwtProperties();
            properties.setSecret("test-only-secret-for-database-session-regression");
            return properties;
        }

        @Bean
        JwtUtil jwtUtil() {
            return new JwtUtil();
        }

        /** 桩缓存：读永远未命中，让数据库回归不受 Redis 干扰。 */
        @SuppressWarnings("unchecked")
        @Bean
        RedisTemplate<String, String> redisTemplate() {
            RedisTemplate<String, String> template = mock(RedisTemplate.class);
            when(template.opsForValue()).thenReturn(mock(ValueOperations.class));
            return template;
        }

        @Bean
        AuthSessionService authSessionService() {
            return new AuthSessionServiceImpl();
        }
    }
}
