package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import io.minio.BucketExistsArgs;
import io.minio.CopyObjectArgs;
import io.minio.CopySource;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 基于 MinIO 对象存储的实现：
 * - 启动时自动检查并创建音频/封面/头像桶；
 * - 封面与头像桶配置公开读策略，音频桶保持私有；
 * - 支持图片直传与大音频 Presigned PUT 预签名直传。
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "minio", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MinioStorageService implements StorageService, ApplicationRunner {

    private final MinioClient minioClient;
    private final MinioClient presignClient;
    private final MinioProperties props;
    private volatile boolean bucketsInitialized = false;

    public MinioStorageService(
            MinioClient minioClient,
            @Qualifier("minioPresignClient") MinioClient presignClient,
            MinioProperties props) {
        this.minioClient = minioClient;
        this.presignClient = presignClient;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureBucketsReady();
        } catch (Exception e) {
            if (props.isFailFast()) {
                throw new IllegalStateException("初始化 MinIO 存储桶失败", e);
            }
            log.warn("启动时初始化 MinIO 存储桶失败（将在首次请求时重试）: {}", e.toString());
        }
    }

    void ensureBucketsReady() {
        if (bucketsInitialized) {
            return;
        }
        synchronized (this) {
            if (bucketsInitialized) {
                return;
            }
            var buckets = props.getBuckets();
            List<BucketSpec> specs = List.of(
                    new BucketSpec(buckets.getAudio(), false),
                    new BucketSpec(buckets.getCover(), true),
                    new BucketSpec(buckets.getAvatar(), true)
            );
            for (BucketSpec spec : specs) {
                try {
                    boolean exists = minioClient.bucketExists(
                            BucketExistsArgs.builder().bucket(spec.name()).build());
                    if (!exists) {
                        minioClient.makeBucket(
                                MakeBucketArgs.builder().bucket(spec.name()).build());
                        log.info("已自动创建 MinIO 存储桶: {}", spec.name());
                    }
                    if (spec.publicRead()) {
                        minioClient.setBucketPolicy(SetBucketPolicyArgs.builder()
                                .bucket(spec.name())
                                .config(publicReadPolicyJson(spec.name()))
                                .build());
                        log.info("已为 MinIO 存储桶配置公开读策略: {}", spec.name());
                    }
                } catch (Exception e) {
                    throw new IllegalStateException("初始化 MinIO 存储桶 " + spec.name() + " 失败", e);
                }
            }
            bucketsInitialized = true;
        }
    }

    @Override
    public FileUploadVO uploadImage(MultipartFile file, ImageCategory category) {
        var validated = StorageFileValidator.validateImage(file);
        String bucket = resolveImageBucket(category);
        ensureBucketsReady();

        try (ByteArrayInputStream stream = new ByteArrayInputStream(validated.bytes())) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(validated.objectKey())
                    .stream(stream, validated.bytes().length, -1)
                    .contentType(validated.contentType())
                    .build());
        } catch (Exception e) {
            log.error("上传图片至 MinIO 失败 (bucket={}, key={})", bucket, validated.objectKey(), e);
            throw new BusinessException("文件上传失败，请稍后重试");
        }

        String url = buildObjectUrl(bucket, validated.objectKey());
        return new FileUploadVO(url, bucket, validated.objectKey(), validated.contentType(), validated.bytes().length);
    }

    @Override
    public PresignUploadVO presignAudioUpload(AudioPresignDTO request) {
        var validated = StorageFileValidator.validateAudio(request);
        String bucket = props.getBuckets().getAudio();
        int expireSeconds = props.getPresignExpireSeconds();
        ensureBucketsReady();

        String uploadUrl;
        try {
            uploadUrl = presignClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.PUT)
                    .bucket(bucket)
                    .object(validated.objectKey())
                    .expiry(expireSeconds, TimeUnit.SECONDS)
                    .build());
        } catch (Exception e) {
            log.error("生成 MinIO 音频预签名 PUT URL 失败 (bucket={}, key={})", bucket, validated.objectKey(), e);
            throw new BusinessException("生成直传地址失败，请稍后重试");
        }

        String objectUrl = buildObjectUrl(bucket, validated.objectKey());
        return new PresignUploadVO(
                uploadUrl,
                bucket,
                validated.objectKey(),
                "PUT",
                validated.contentType(),
                expireSeconds,
                StorageFileValidator.MAX_AUDIO_BYTES,
                objectUrl
        );
    }

    @Override
    public String presignAudioRead(String bucket, String objectKey) {
        return presignAudioRead(bucket, objectKey, props.getPresignExpireSeconds());
    }

    @Override
    public String presignAudioRead(String bucket, String objectKey, int expireSeconds) {
        if (bucket == null || bucket.isBlank() || objectKey == null || objectKey.isBlank()
                || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new IllegalArgumentException("对象存储路径不合法");
        }
        if (expireSeconds <= 0) {
            throw new IllegalArgumentException("有效期必须大于0秒");
        }
        try {
            return presignClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(objectKey)
                    .expiry(expireSeconds, TimeUnit.SECONDS)
                    .build());
        } catch (Exception e) {
            log.error("生成 MinIO 音频预签名 GET 播放 URL 失败 (bucket={}, key={})", bucket, objectKey, e);
            throw new BusinessException("生成音频播放地址失败，请稍后重试");
        }
    }

    @Override
    public Path downloadToTempFile(String bucket, String objectKey) throws IOException {
        return download(GetObjectArgs.builder().bucket(bucket).object(objectKey).build(), objectKey);
    }

    @Override
    public Path downloadToTempFile(String bucket, String objectKey, String expectedEtag) throws IOException {
        return download(GetObjectArgs.builder().bucket(bucket).object(objectKey)
                .matchETag(requiredEtagHeader(expectedEtag)).build(), objectKey);
    }

    private Path download(GetObjectArgs request, String objectKey) throws IOException {
        String ext = extractTempExtension(objectKey);
        Path tempFile = Files.createTempFile("lyric-minio-", ext);
        try (InputStream stream = minioClient.getObject(request)) {
            Files.copy(stream, tempFile, StandardCopyOption.REPLACE_EXISTING);
            return tempFile;
        } catch (IOException e) {
            Files.deleteIfExists(tempFile);
            throw e;
        } catch (Exception e) {
            Files.deleteIfExists(tempFile);
            throw new IOException("从 MinIO 下载音频失败: " + request.bucket() + "/" + objectKey, e);
        }
    }

    @Override
    public StorageObjectStat statObject(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        try {
            StatObjectResponse stat = minioClient.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return new StorageObjectStat(stat.size(), normalizeEtag(stat.etag()), stat.contentType());
        } catch (ErrorResponseException e) {
            String code = e.errorResponse() == null ? "" : e.errorResponse().code();
            if ("NoSuchKey".equals(code) || "NoSuchObject".equals(code) || "NoSuchBucket".equals(code)
                    || (e.response() != null && e.response().code() == 404)) {
                return null;
            }
            log.error("查询 MinIO 对象元数据失败 (bucket={}, key={})", bucket, objectKey, e);
            throw new BusinessException("校验对象元数据失败，请稍后重试");
        } catch (Exception e) {
            log.error("查询 MinIO 对象元数据失败 (bucket={}, key={})", bucket, objectKey, e);
            throw new BusinessException("校验对象元数据失败，请稍后重试");
        }
    }

    @Override
    public byte[] readObjectHead(String bucket, String objectKey, int maxBytes) throws IOException {
        validateBucketAndKey(bucket, objectKey);
        if (maxBytes <= 0) {
            return new byte[0];
        }
        try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .offset(0L)
                .length((long) maxBytes)
                .build())) {
            return stream.readNBytes(maxBytes);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("读取 MinIO 对象文件头失败: " + bucket + "/" + objectKey, e);
        }
    }

    @Override
    public void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        copyObject(CopySource.builder().bucket(sourceBucket).object(sourceKey).build(), targetBucket, targetKey);
    }

    @Override
    public void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey,
                           String expectedSourceEtag) {
        copyObject(CopySource.builder().bucket(sourceBucket).object(sourceKey)
                .matchETag(requiredEtagHeader(expectedSourceEtag)).build(), targetBucket, targetKey);
    }

    private void copyObject(CopySource source, String targetBucket, String targetKey) {
        String sourceBucket = source.bucket();
        String sourceKey = source.object();
        validateBucketAndKey(sourceBucket, sourceKey);
        validateBucketAndKey(targetBucket, targetKey);
        try {
            minioClient.copyObject(CopyObjectArgs.builder()
                    .bucket(targetBucket)
                    .object(targetKey)
                    .source(source)
                    .build());
        } catch (ErrorResponseException e) {
            if (e.errorResponse() != null && "PreconditionFailed".equals(e.errorResponse().code())) {
                throw new BusinessException("音频对象版本已变更，请重新校验后再提交");
            }
            log.error("复制 MinIO 对象失败 ({}/{} -> {}/{})", sourceBucket, sourceKey, targetBucket, targetKey, e);
            throw new BusinessException("固化音频文件失败，请稍后重试");
        } catch (Exception e) {
            log.error("复制 MinIO 对象失败 ({}/{} -> {}/{})", sourceBucket, sourceKey, targetBucket, targetKey, e);
            throw new BusinessException("固化音频文件失败，请稍后重试");
        }
    }

    @Override
    public void deleteObject(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception e) {
            log.error("删除 MinIO 对象失败 (bucket={}, key={})", bucket, objectKey, e);
            throw new BusinessException("删除对象失败: " + e.getMessage());
        }
    }

    @Override
    public void putLocalFile(String bucket, String objectKey, Path localFile, String contentType) throws IOException {
        validateBucketAndKey(bucket, objectKey);
        if (localFile == null || !Files.isRegularFile(localFile)) {
            throw new IOException("本地源文件不存在: " + localFile);
        }
        ensureBucketsReady();
        long size = Files.size(localFile);
        try (InputStream stream = Files.newInputStream(localFile)) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(stream, size, -1)
                    .contentType(contentType != null && !contentType.isBlank()
                            ? contentType : "application/octet-stream")
                    .build());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("上传本地文件至 MinIO 失败: " + bucket + "/" + objectKey, e);
        }
    }

    @Override
    public String buildPublicUrl(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        return buildObjectUrl(bucket, objectKey);
    }

    private static void validateBucketAndKey(String bucket, String objectKey) {
        if (bucket == null || bucket.isBlank() || objectKey == null || objectKey.isBlank()
                || objectKey.startsWith("/") || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new IllegalArgumentException("对象存储路径不合法");
        }
    }

    private static String normalizeEtag(String etag) {
        if (etag == null) {
            return null;
        }
        String trimmed = etag.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String requiredEtagHeader(String etag) {
        String normalized = normalizeEtag(etag);
        if (normalized == null || normalized.isBlank() || normalized.contains("\"") || normalized.equals("*")) {
            throw new IllegalArgumentException("对象缺少有效的 ETag");
        }
        return "\"" + normalized + "\"";
    }

    private String extractTempExtension(String objectKey) {
        int dot = objectKey.lastIndexOf('.');
        int slash = objectKey.lastIndexOf('/');
        if (dot > slash && dot < objectKey.length() - 1) {
            String ext = objectKey.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (ext.matches("[a-z0-9]{1,10}")) {
                return "." + ext;
            }
        }
        return ".audio";
    }

    private String resolveImageBucket(ImageCategory category) {
        return category == ImageCategory.AVATAR
                ? props.getBuckets().getAvatar()
                : props.getBuckets().getCover();
    }

    private String buildObjectUrl(String bucket, String objectKey) {
        return props.resolvePublicEndpoint() + "/" + bucket + "/" + objectKey;
    }

    static String publicReadPolicyJson(String bucket) {
        return """
                {
                  "Version": "2012-10-17",
                  "Statement": [
                    {
                      "Effect": "Allow",
                      "Principal": {"AWS": ["*"]},
                      "Action": ["s3:GetObject"],
                      "Resource": ["arn:aws:s3:::%s/*"]
                    }
                  ]
                }
                """.formatted(bucket);
    }

    private record BucketSpec(String name, boolean publicRead) {
    }
}
