package com.example.firstspringboot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置：提供 key/value 均为 String 的 RedisTemplate。
 *
 * 统一使用 String 序列化是刻意选择：本项目 Lua 脚本（滑动窗口限流、登录失败计数）
 * 与图形验证码的 getAndDelete 原子消费均按纯字符串读写，混合 JSON 序列化会让
 * 脚本侧出现带引号的值，且 Redis 里的 key 可直接人工排查。业务对象需要结构化时
 * 由服务层自行用 ObjectMapper 转字符串。
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, String> redisTemplate(
            RedisConnectionFactory redisConnectionFactory
    ) {
        RedisTemplate<String, String> redisTemplate = new RedisTemplate<>();

        redisTemplate.setConnectionFactory(redisConnectionFactory);

        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        redisTemplate.setKeySerializer(stringSerializer);
        redisTemplate.setValueSerializer(stringSerializer);
        redisTemplate.setHashKeySerializer(stringSerializer);
        redisTemplate.setHashValueSerializer(stringSerializer);

        redisTemplate.afterPropertiesSet();

        return redisTemplate;
    }
}
