package com.example.firstspringboot.config;

import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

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
