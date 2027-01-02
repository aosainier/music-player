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

/**
 * 一起听歌房间广播：本实例直接回调本地订阅者，同时通过 Redis 频道
 * 跨实例转发房间快照。Redis 暂不可用时只记录 debug 日志并降级，
 * 由定时任务按固定间隔重试订阅恢复。
 */
@Slf4j
@Component
public class RoomBroadcast {

    /** 房间快照广播的 Redis 频道 */
    private static final String CHANNEL = "listen:events:v1";

    /** 订阅断开后的重连间隔（毫秒） */
    private static final long RECONNECT_INTERVAL_MS = 5000;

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

    /** 注册本实例的快照接收回调。 */
    public void subscribe(Consumer<RoomSnapshotVO> receiver) {
        local = receiver;
    }

    /** 定时重连 Redis 订阅，失败时停止监听容器等待下一轮。 */
    @Scheduled(fixedDelay = RECONNECT_INTERVAL_MS)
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

    /** 先本地回调，再经 Redis 频道广播给其他实例；Redis 不可用时静默降级。 */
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
