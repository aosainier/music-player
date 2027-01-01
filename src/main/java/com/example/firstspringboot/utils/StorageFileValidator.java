package com.example.firstspringboot.utils;

import com.example.firstspringboot.dto.AudioPresignDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 上传文件统一校验工具：严格校验大小、MIME 类型和图片魔数，
 * 并生成不含用户输入路径片段的唯一对象键。
 */
public class StorageFileValidator {

    /** JPEG 文件头：FF D8 FF */
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    /** PNG 文件头：89 50 4E 47 0D 0A 1A 0A */
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    public static final long MAX_AUDIO_BYTES = 50L * 1024 * 1024;
    public static final String MINIO_PREFIX = AudioUrlUtil.MINIO_PREFIX;
    public static final String TEMP_AUDIO_PREFIX = "tmp/";
    private static final String FINAL_AUDIO_PREFIX = "songs/";

    private static final DateTimeFormatter KEY_MONTH = DateTimeFormatter.ofPattern("yyyy/MM");

    private static final Map<String, Set<String>> IMAGE_MIME_BY_EXT = Map.of(
            "jpg", Set.of("image/jpeg", "image/jpg"),
            "png", Set.of("image/png"),
            "webp", Set.of("image/webp")
    );

    private static final Map<String, String> CANONICAL_IMAGE_MIME = Map.of(
            "jpg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private static final Map<String, Set<String>> AUDIO_MIME_BY_EXT = Map.of(
            "mp3", Set.of("audio/mpeg", "audio/mp3"),
            "flac", Set.of("audio/flac", "audio/x-flac"),
            "wav", Set.of("audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave")
    );

    private static final Map<String, String> CANONICAL_AUDIO_MIME = Map.of(
            "mp3", "audio/mpeg",
            "flac", "audio/flac",
            "wav", "audio/wav"
    );

    private StorageFileValidator() {
    }

    /**
     * 按文件魔数识别图片类型，扩展名以识别结果为准，不采信客户端文件名。
     * 仅放行 JPEG/PNG/WebP，杜绝 SVG/HTML 等可执行内容伪装图片后
     * 经 /uploads 静态直出形成存储型 XSS。
     */
    public static String imageExtension(byte[] contents) {
        if (startsWith(contents, JPEG_MAGIC)) {
            return "jpg";
        }
        if (startsWith(contents, PNG_MAGIC)) {
            return "png";
        }
        if (contents.length >= 12 && contents[0] == 'R' && contents[1] == 'I' && contents[2] == 'F'
                && contents[3] == 'F' && contents[8] == 'W' && contents[9] == 'E'
                && contents[10] == 'B' && contents[11] == 'P') {
            return "webp";
        }
        throw new IllegalArgumentException("头像仅支持 JPG、PNG 或 WebP 图片");
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    public static ValidatedImage validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片大小不能超过 5MB");
        }

        String declaredMime = normalizeMime(file.getContentType());
        if (declaredMime == null) {
            throw new IllegalArgumentException("缺少图片 MIME 类型");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("读取上传图片失败", e);
        }
        if (bytes.length == 0) {
            throw new IllegalArgumentException("请选择要上传的图片");
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片大小不能超过 5MB");
        }

        String detectedExt;
        try {
            detectedExt = imageExtension(bytes);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("图片仅支持 JPG、PNG 或 WebP 格式");
        }

        Set<String> allowedMimes = IMAGE_MIME_BY_EXT.get(detectedExt);
        if (allowedMimes == null || !allowedMimes.contains(declaredMime)) {
            throw new IllegalArgumentException("图片 MIME 类型与实际文件内容不匹配（仅支持 jpg/png/webp）");
        }

        String canonicalMime = CANONICAL_IMAGE_MIME.get(detectedExt);
        return new ValidatedImage(bytes, detectedExt, canonicalMime, generateObjectKey(detectedExt));
    }

    public static ValidatedAudio validateAudio(AudioPresignDTO request) {
        if (request == null || request.getFileName() == null || request.getFileName().isBlank()) {
            throw new IllegalArgumentException("音频文件名不能为空");
        }
        if (request.getFileSize() == null || request.getFileSize() <= 0) {
            throw new IllegalArgumentException("音频文件大小必须大于 0");
        }
        if (request.getFileSize() > MAX_AUDIO_BYTES) {
            throw new IllegalArgumentException("音频文件大小不能超过 50MB");
        }

        String extension = extractExtension(request.getFileName());
        Set<String> allowedMimes = AUDIO_MIME_BY_EXT.get(extension);
        if (allowedMimes == null) {
            throw new IllegalArgumentException("音频仅支持 mp3、flac 或 wav 格式");
        }

        String declaredMime = normalizeMime(request.getContentType());
        if (declaredMime != null && !allowedMimes.contains(declaredMime)) {
            throw new IllegalArgumentException("音频 MIME 类型与文件扩展名不匹配");
        }

        String canonicalMime = CANONICAL_AUDIO_MIME.get(extension);
        return new ValidatedAudio(extension, canonicalMime, TEMP_AUDIO_PREFIX + generateObjectKey(extension));
    }

    public static String toFinalAudioKey(String tempKey) {
        if (tempKey == null || tempKey.isBlank()) {
            throw new IllegalArgumentException("音频对象键不能为空");
        }
        String trimmed = tempKey.trim();
        if (trimmed.startsWith(FINAL_AUDIO_PREFIX)) {
            return trimmed;
        }
        String rest = trimmed.startsWith(TEMP_AUDIO_PREFIX)
                ? trimmed.substring(TEMP_AUDIO_PREFIX.length())
                : trimmed;
        return FINAL_AUDIO_PREFIX + rest;
    }

    private static String generateObjectKey(String extension) {
        String monthPrefix = LocalDate.now(ZoneOffset.UTC).format(KEY_MONTH);
        return monthPrefix + "/" + UUID.randomUUID() + "." + extension;
    }

    private static String normalizeMime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        int semicolon = raw.indexOf(';');
        String base = semicolon >= 0 ? raw.substring(0, semicolon) : raw;
        String normalized = base.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private static String extractExtension(String fileName) {
        String normalized = fileName.replace('\\', '/');
        String baseName = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        int dot = baseName.lastIndexOf('.');
        if (dot <= 0 || dot == baseName.length() - 1) {
            throw new IllegalArgumentException("音频仅支持 mp3、flac 或 wav 格式");
        }
        return baseName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    @Getter
    @AllArgsConstructor
    public static class ValidatedImage {
        private byte[] bytes;
        private String extension;
        private String contentType;
        private String objectKey;
    }

    @Getter
    @AllArgsConstructor
    public static class ValidatedAudio {
        private String extension;
        private String contentType;
        private String objectKey;
    }
}
