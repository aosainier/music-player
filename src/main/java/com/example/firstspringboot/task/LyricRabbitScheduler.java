package com.example.firstspringboot.task;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.mapper.LyricJobOutboxMapper;
import com.example.firstspringboot.service.LyricGenerationService;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 定时向 RabbitMQ 投递到期的歌词生成任务，消费消息后按任务 ID 触发处理。
 */
@Slf4j
@Component
@NoArgsConstructor
@AllArgsConstructor
@ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
public class LyricRabbitScheduler {

    /** 投递失败后的重试间隔（毫秒） */
    private static final long RETRY_MS = 5_000;

    /** 当前调度实例抢占投递任务的有效期（毫秒） */
    private static final long RESERVATION_MS = 10_000;

    /** 消息投递成功后再次检查任务的间隔（毫秒） */
    private static final long CHECK_DELIVERY_MS = 300_000;

    /** 等待 RabbitMQ 发布确认的超时时间（秒） */
    private static final long CONFIRM_TIMEOUT_SECONDS = 3;

    @Resource
    private LyricJobOutboxMapper lyricJobOutboxMapper;

    @Resource
    private RabbitTemplate rabbitTemplate;

    @Resource
    private LyricProperties lyricProperties;

    @Resource
    private LyricGenerationService lyricGenerationService;

    private Clock clock = Clock.systemUTC();

    @Scheduled(fixedDelayString = "${lyric.generation.rabbit.dispatch-delay-ms:1000}")
    public void publishDue() {
        if (!lyricProperties.getGeneration().isEnabled()) {
            return;
        }
        long now = clock.millis();
        var options = lyricProperties.getGeneration().getRabbit();
        for (var dispatch : lyricJobOutboxMapper.due(now, options.getBatchSize())) {
            long jobId = dispatch.getJobId();
            long reservedUntil = clock.millis() + RESERVATION_MS;
            if (lyricJobOutboxMapper.postpone(jobId, dispatch.getDispatchAfter(), reservedUntil) == 0) {
                continue;
            }
            try {
                sendAndConfirm(options.getQueue(), jobId);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException | ExecutionException | TimeoutException e) {
                // 如果任务已被领取或重新调度，保留最新的投递时间。
                lyricJobOutboxMapper.postpone(jobId, reservedUntil, clock.millis() + RETRY_MS);
                log.warn("歌词任务 {} 投递失败，保留待投递记录：{}", jobId, e.toString());
                return;
            }
            lyricJobOutboxMapper.postpone(jobId, reservedUntil, clock.millis() + CHECK_DELIVERY_MS);
        }
    }

    private void sendAndConfirm(String queue, long jobId)
            throws InterruptedException, ExecutionException, TimeoutException {
        var correlation = new CorrelationData();
        rabbitTemplate.convertAndSend("", queue, Long.toString(jobId), message -> {
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
        }, correlation);
        var confirm = correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        // 即使交换机确认接收，无法路由到队列的消息也需要重试。
        if (!confirm.isAck() || correlation.getReturned() != null) {
            throw new IllegalStateException("RabbitMQ did not accept the lyric job");
        }
    }

    @RabbitListener(queues = "${lyric.generation.rabbit.queue:music.lyric.jobs}",
            concurrency = "${lyric.generation.rabbit.concurrency:2}",
            autoStartup = "${lyric.generation.enabled:true}")
    public void consume(String payload) {
        long jobId;
        try {
            jobId = Long.parseLong(payload);
            if (jobId <= 0) {
                throw new NumberFormatException("jobId must be positive");
            }
        } catch (NumberFormatException e) {
            throw new AmqpRejectAndDontRequeueException("Invalid lyric job ID", e);
        }
        lyricGenerationService.processDispatchedJob(jobId);
    }
}
