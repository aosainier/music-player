package com.example.firstspringboot.room.web;

import com.example.firstspringboot.room.RoomSnapshot;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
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
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final RedisMessageListenerContainer listener = new RedisMessageListenerContainer();
    private volatile Consumer<RoomSnapshot> local = snapshot -> {};

    public RoomBroadcast(StringRedisTemplate redis, ObjectMapper mapper, RedisConnectionFactory factory) {
        this.redis = redis;
        this.mapper = mapper;
        listener.setConnectionFactory(factory);
        listener.addMessageListener((message, pattern) -> {
            try {
                local.accept(mapper.readValue(message.getBody(), RoomSnapshot.class));
            } catch (Exception e) {
                log.debug("忽略无效的房间广播", e);
            }
        }, new ChannelTopic(CHANNEL));
        listener.afterPropertiesSet();
    }

    public void subscribe(Consumer<RoomSnapshot> receiver) {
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

    public void publish(RoomSnapshot snapshot) {
        local.accept(snapshot);
        try {
            redis.convertAndSend(CHANNEL, mapper.writeValueAsString(snapshot));
        } catch (RuntimeException | JsonProcessingException e) {
            log.debug("房间广播暂时不可用", e);
        }
    }

    @PreDestroy
    public void close() throws Exception {
        listener.destroy();
    }
}
