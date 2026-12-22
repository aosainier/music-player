package com.example.firstspringboot.service;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.mapper.LyricJobOutboxMapper;
import com.example.firstspringboot.service.impl.LyricGenerationServiceImpl;
import lombok.RequiredArgsConstructor;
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

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
public class LyricRabbitScheduler {
    private static final long RETRY_MS = 5_000;
    private static final long RESERVATION_MS = 10_000;
    private static final long CHECK_DELIVERY_MS = 300_000;

    private final LyricJobOutboxMapper outbox;
    private final RabbitTemplate rabbit;
    private final LyricProperties props;
    private final LyricGenerationServiceImpl generation;
    private Clock clock = Clock.systemUTC();

    @Scheduled(fixedDelayString = "${lyric.generation.rabbit.dispatch-delay-ms:1000}")
    public void publishDue() {
        if (!props.getGeneration().isEnabled()) {
            return;
        }
        long now = clock.millis();
        var options = props.getGeneration().getRabbit();
        for (var dispatch : outbox.due(now, options.getBatchSize())) {
            long jobId = dispatch.jobId();
            long reservedUntil = clock.millis() + RESERVATION_MS;
            if (outbox.postpone(jobId, dispatch.dispatchAfter(), reservedUntil) == 0) {
                continue;
            }
            try {
                var correlation = new CorrelationData();
                rabbit.convertAndSend("", options.getQueue(), Long.toString(jobId), message -> {
                    message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    return message;
                }, correlation);
                var confirm = correlation.getFuture().get(3, TimeUnit.SECONDS);
                if (!confirm.isAck() || correlation.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ did not accept the lyric job");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException | ExecutionException | TimeoutException e) {
                // Retry only if a claim or a new job state has not already rescheduled this row.
                outbox.postpone(jobId, reservedUntil, clock.millis() + RETRY_MS);
                log.warn("歌词任务 {} 投递失败，保留待投递记录：{}", jobId, e.toString());
                return;
            }
            outbox.postpone(jobId, reservedUntil, clock.millis() + CHECK_DELIVERY_MS);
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
        generation.processDispatchedJob(jobId);
    }
}
