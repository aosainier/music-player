package com.example.firstspringboot;

import com.example.firstspringboot.common.StorageMigrationCommand;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
public class FirstSpringbootApplication {

    public static void main(String[] args) {
        var arguments = new DefaultApplicationArguments(args);
        if (arguments.containsOption("storage-migration.action")) {
            StorageMigrationCommand.run(arguments, args);
            return;
        }
        SpringApplication.run(FirstSpringbootApplication.class, args);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "music.scheduling.enabled", matchIfMissing = true)
    static class SchedulingConfiguration {
    }
}
