package com.example.firstspringboot.config;

import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * 歌词任务 RabbitMQ 队列装配。
 *
 * <p>RabbitMQ 调度开启（{@code lyric.generation.rabbit.enabled=true}）时注册
 * 持久化任务队列；monitoring 环境额外通过 ApplicationRunner 在启动时
 * 独立主动声明队列，保证监控采集的队列待消费指标有对象可采。
 */
@Configuration(proxyBeanMethods = false)
public class LyricRabbitConfig {

    // 监控环境可能未启用歌词任务监听器，启动时主动声明队列。
    @Bean
    @Profile("monitoring")
    public ApplicationRunner declareMonitoredQueue(AmqpAdmin amqpAdmin, LyricProperties lyricProperties) {
        return args -> amqpAdmin.declareQueue(lyricJobsQueue(lyricProperties));
    }

    @Bean
    @ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
    public Queue lyricJobsQueue(LyricProperties lyricProperties) {
        return QueueBuilder.durable(lyricProperties.getGeneration().getRabbit().getQueue()).build();
    }
}
