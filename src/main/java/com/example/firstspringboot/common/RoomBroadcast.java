package com.example.firstspringboot.common;

import com.example.firstspringboot.vo.RoomSnapshotVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

@Slf4j
@Component
public class RoomBroadcast {
    private static final String CHANNEL = "listen:events:v1";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RedisConnectionFactory redisConnectionFactory;

    private final RedisMessageListenerContainer listener = new RedisMessageListenerContainer();
    private volatile Consumer<RoomSnapshotVO> local = snapshot -> {};

    @PostConstruct
    void initialize() {
        listener.setConnectionFactory(redisConnectionFactory);
        listener.addMessageListener((message, pattern) -> {
            try {
                local.accept(objectMapper.readValue(message.getBody(), RoomSnapshotVO.class));
            } catch (Exception e) {
                log.debug("忽略无效的房间广播", e);
            }
        }, new ChannelTopic(CHANNEL));
        listener.afterPropertiesSet();
    }

    public void subscribe(Consumer<RoomSnapshotVO> receiver) {
        local = receiver;
    }

    @Scheduled(fixedDelay = 5000)
    public void connect() {
        if (!listener.isRunning()) {
            try {
                listener.start();
            } catch (RuntimeException e) {
                listener.stop();
                log.debug("暂时无法订阅房间广播", e);
            }
        }
    }

    public void publish(RoomSnapshotVO snapshot) {
        local.accept(snapshot);
        try {
            stringRedisTemplate.convertAndSend(CHANNEL, objectMapper.writeValueAsString(snapshot));
        } catch (RuntimeException | JsonProcessingException e) {
            log.debug("房间广播暂时不可用", e);
        }
    }

    @PreDestroy
    public void close() throws Exception {
        listener.destroy();
    }
}
