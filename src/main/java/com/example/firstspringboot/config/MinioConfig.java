package com.example.firstspringboot.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * MinIO 客户端装配：主客户端用于服务端建桶与上传，
 * 当 publicEndpoint 与 endpoint 不同时单独装配固定 region 的签名客户端以保证 SigV4 Host 一致。
 */
@Configuration
@ConditionalOnProperty(prefix = "minio", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MinioConfig {

    private static final String DEFAULT_REGION = "us-east-1";

    @Bean
    @Primary
    public MinioClient minioClient(MinioProperties minioProperties) {
        return MinioClient.builder()
                .endpoint(minioProperties.normalizedEndpoint())
                .credentials(minioProperties.getAccessKey(), minioProperties.getSecretKey())
                .build();
    }

    @Bean
    @Qualifier("minioPresignClient")
    public MinioClient minioPresignClient(MinioProperties minioProperties, MinioClient minioClient) {
        String publicEndpoint = minioProperties.resolvePublicEndpoint();
        if (publicEndpoint.isEmpty() || publicEndpoint.equals(minioProperties.normalizedEndpoint())) {
            return minioClient;
        }
        // 指定 region 避免签名客户端在生成 URL 时向公网地址发起桶区域探测。
        return MinioClient.builder()
                .endpoint(publicEndpoint)
                .region(DEFAULT_REGION)
                .credentials(minioProperties.getAccessKey(), minioProperties.getSecretKey())
                .build();
    }
}
