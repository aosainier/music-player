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
    // The demo disables the worker, so the listener won't open a connection to declare its queue.
    @Bean
    @Profile("monitoring")
    ApplicationRunner declareMonitoredQueue(AmqpAdmin admin, LyricProperties props) {
        return args -> admin.declareQueue(lyricJobsQueue(props));
    }

    @Bean
    @ConditionalOnProperty(prefix = "lyric.generation.rabbit", name = "enabled", havingValue = "true")
    Queue lyricJobsQueue(LyricProperties props) {
        return QueueBuilder.durable(props.getGeneration().getRabbit().getQueue()).build();
    }
}
