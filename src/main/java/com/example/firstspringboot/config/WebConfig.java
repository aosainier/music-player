package com.example.firstspringboot.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web资源配置
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {

        registry.addResourceHandler("/uploads/avatar/**")
                .addResourceLocations("file:uploads/avatar/");
        registry.addResourceHandler("/uploads/cover/**")
                .addResourceLocations("file:uploads/cover/");
    }
}
