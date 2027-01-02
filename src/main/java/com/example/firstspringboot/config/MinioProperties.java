package com.example.firstspringboot.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * MinIO 对象存储配置，对应 application.yml 的 minio 节点。
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "minio")
public class MinioProperties {

    /** 是否启用 MinIO 对象存储；设为 false 时回退至本地磁盘兼容模式。 */
    private boolean enabled = true;

    /** 启动建桶失败时是否立即终止应用启动。 */
    private boolean failFast = false;

    /** MinIO S3 API 内网/服务端访问地址。 */
    private String endpoint = "http://localhost:9000";

    /** 可选：对外返回 URL 及预签名直传地址使用的公网端点，留空则沿用 endpoint。 */
    private String publicEndpoint = "";

    /** MinIO 访问账号（access key）。 */
    private String accessKey = "";

    /** MinIO 访问密钥（secret key）。 */
    private String secretKey = "";

    /** 预签名 PUT URL 有效期（秒）。 */
    @Min(value = 60, message = "预签名 URL 有效期不能小于 60 秒")
    private int presignExpireSeconds = 600;

    /** 公开播放预签名 GET URL 有效期（秒），默认 15 分钟。 */
    @Min(value = 60, message = "播放预签名 URL 有效期不能小于 60 秒")
    private int playUrlExpireSeconds = 900;

    @Valid
    private Buckets buckets = new Buckets();

    public String resolvePublicEndpoint() {
        String raw = (publicEndpoint != null && !publicEndpoint.isBlank()) ? publicEndpoint : endpoint;
        return stripTrailingSlashes(raw);
    }

    public String normalizedEndpoint() {
        return stripTrailingSlashes(endpoint);
    }

    private static String stripTrailingSlashes(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    /** 业务桶名：audio 为私有音频桶（预签名直传与播放），cover 与 avatar 为公开读桶。 */
    @Data
    public static class Buckets {

        @NotBlank(message = "音频桶名不能为空")
        private String audio = "music-audio";

        @NotBlank(message = "封面桶名不能为空")
        private String cover = "music-cover";

        @NotBlank(message = "头像桶名不能为空")
        private String avatar = "music-avatar";
    }
}
