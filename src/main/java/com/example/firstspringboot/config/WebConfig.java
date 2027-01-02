package com.example.firstspringboot.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 资源配置：将 /uploads/avatar 与 /uploads/cover 映射到本地 uploads 目录，
 * 供本地磁盘存储兼容模式读取头像与封面静态资源。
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
