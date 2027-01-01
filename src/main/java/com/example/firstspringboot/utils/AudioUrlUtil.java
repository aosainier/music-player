package com.example.firstspringboot.utils;

import com.example.firstspringboot.dto.MinioLocationDTO;

/** 识别旧版本地音频地址和 MinIO 对象路径。 */
public class AudioUrlUtil {

    public static final String PUBLIC_PREFIX = "/uploads/music";
    public static final String ADMIN_ROUTE = "/admin/songs/{id}/local-audio";
    public static final String MINIO_PREFIX = "minio://";

    private AudioUrlUtil() {
    }

    public static boolean isLegacyUrl(String url) {
        return url != null && url.startsWith(PUBLIC_PREFIX + "/");
    }

    public static String adminPreviewUrl(Long songId) {
        return ADMIN_ROUTE.replace("{id}", songId.toString());
    }

    public static MinioLocationDTO parseMinioLocation(String rawUrl) {
        if (rawUrl == null || !rawUrl.startsWith(MINIO_PREFIX)) {
            return null;
        }
        String rest = rawUrl.substring(MINIO_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return null;
        }
        String bucket = rest.substring(0, slash).trim();
        String objectKey = rest.substring(slash + 1).trim();
        if (bucket.isEmpty() || objectKey.isEmpty() || objectKey.contains("..") || objectKey.contains("\\")) {
            return null;
        }
        return new MinioLocationDTO(bucket, objectKey);
    }
}
