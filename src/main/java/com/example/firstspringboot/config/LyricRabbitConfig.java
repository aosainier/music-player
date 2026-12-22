package com.example.firstspringboot.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
public class LyricRabbitConfig {
    @Bean
    Queue lyricJobsQueue(LyricProperties props) {
        return QueueBuilder.durable(props.getGeneration().getRabbit().getQueue()).build();
    }
}
