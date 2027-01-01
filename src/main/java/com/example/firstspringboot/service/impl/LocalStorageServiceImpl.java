package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.dto.StorageObjectStatDTO;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.utils.StorageFileValidator;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 本地磁盘兼容实现（minio.enabled=false 时生效）：
 * 图片落盘至 uploads/avatar 或 uploads/cover 并由 WebConfig 暴露为 /uploads/**，
 * 大音频预签名直传需启用 MinIO 对象存储。
 */
@Service("localStorageService")
@ConditionalOnProperty(prefix = "minio", name = "enabled", havingValue = "false")
public class LocalStorageServiceImpl implements StorageService {

    private Path rootDirectory;

    public LocalStorageServiceImpl() {
        this(Path.of("uploads"));
    }

    LocalStorageServiceImpl(Path rootDirectory) {
        this.rootDirectory = rootDirectory;
    }

    @Override
    public FileUploadVO uploadImage(MultipartFile file, ImageCategory category) {
        var validated = StorageFileValidator.validateImage(file);
        String folder = category.folder();
        Path target = rootDirectory.resolve(folder).resolve(validated.getObjectKey()).normalize();
        if (!target.startsWith(rootDirectory.toAbsolutePath().normalize()) && !target.startsWith(rootDirectory.normalize())) {
            throw new IllegalArgumentException("非法文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, validated.getBytes(), StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new IllegalStateException("本地保存图片失败", e);
        }
        String url = "/uploads/" + folder + "/" + validated.getObjectKey();
        return new FileUploadVO(url, "local-" + folder, validated.getObjectKey(), validated.getContentType(), validated.getBytes().length);
    }

    @Override
    public PresignUploadVO presignAudioUpload(AudioPresignDTO request) {
        StorageFileValidator.validateAudio(request);
        throw new BusinessException("当前为本地存储兼容模式，请启用 MinIO（MINIO_ENABLED=true）后使用音频直传");
    }

    @Override
    public String presignAudioRead(String bucket, String objectKey) {
        if (bucket == null || bucket.isBlank() || objectKey == null || objectKey.isBlank()
                || objectKey.startsWith("/") || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new IllegalArgumentException("对象存储路径不合法");
        }
        return "/uploads/music/" + objectKey;
    }

    @Override
    public String presignAudioRead(String bucket, String objectKey, int expireSeconds) {
        return presignAudioRead(bucket, objectKey);
    }

    @Override
    public Path downloadToTempFile(String bucket, String objectKey) throws IOException {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new IOException("本地兼容模式无法读取对象: " + bucket + "/" + objectKey);
        }
        Path candidate = rootDirectory.resolve("music").resolve(objectKey).normalize();
        if (!candidate.startsWith(rootDirectory.normalize()) || !Files.isRegularFile(candidate)) {
            throw new IOException("当前为本地存储兼容模式，无法读取 MinIO 对象: " + bucket + "/" + objectKey);
        }
        String ext = objectKey.contains(".") ? objectKey.substring(objectKey.lastIndexOf('.')) : ".audio";
        Path tempFile = Files.createTempFile("lyric-local-", ext);
        Files.copy(candidate, tempFile, StandardCopyOption.REPLACE_EXISTING);
        return tempFile;
    }

    @Override
    public Path downloadToTempFile(String bucket, String objectKey, String expectedEtag) throws IOException {
        throw new UnsupportedOperationException("当前存储实现不支持按 ETag 下载");
    }

    @Override
    public StorageObjectStatDTO statObject(String bucket, String objectKey) {
        Path path = resolveManagedPath(bucket, objectKey);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            long size = Files.size(path);
            String etag = sha256File(path);
            String contentType = Files.probeContentType(path);
            return new StorageObjectStatDTO(size, etag, contentType);
        } catch (IOException e) {
            throw new BusinessException("读取本地对象元数据失败: " + e.getMessage());
        }
    }

    @Override
    public byte[] readObjectHead(String bucket, String objectKey, int maxBytes) throws IOException {
        Path path = resolveManagedPath(bucket, objectKey);
        if (!Files.isRegularFile(path)) {
            throw new IOException("本地对象不存在: " + bucket + "/" + objectKey);
        }
        if (maxBytes <= 0) {
            return new byte[0];
        }
        try (InputStream in = Files.newInputStream(path)) {
            return in.readNBytes(maxBytes);
        }
    }

    @Override
    public void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        Path source = resolveManagedPath(sourceBucket, sourceKey);
        Path target = resolveManagedPath(targetBucket, targetKey);
        try {
            if (!Files.isRegularFile(source)) {
                throw new BusinessException("源对象不存在: " + sourceBucket + "/" + sourceKey);
            }
            Files.createDirectories(target.getParent());
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException("复制本地对象失败: " + e.getMessage());
        }
    }

    @Override
    public void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey,
                           String expectedSourceEtag) {
        throw new UnsupportedOperationException("当前存储实现不支持按 ETag 复制");
    }

    @Override
    public void deleteObject(String bucket, String objectKey) {
        Path target = resolveManagedPath(bucket, objectKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new BusinessException("删除本地对象失败: " + e.getMessage());
        }
    }

    @Override
    public void putLocalFile(String bucket, String objectKey, Path localFile, String contentType) throws IOException {
        Path target = resolveManagedPath(bucket, objectKey);
        if (localFile == null || !Files.isRegularFile(localFile)) {
            throw new IOException("本地源文件不存在: " + localFile);
        }
        Files.createDirectories(target.getParent());
        Files.copy(localFile, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public String buildPublicUrl(String bucket, String objectKey) {
        return "/uploads/" + bucketToFolder(bucket) + "/" + objectKey;
    }

    private Path resolveManagedPath(String bucket, String objectKey) {
        if (bucket == null || bucket.isBlank() || objectKey == null || objectKey.isBlank()
                || objectKey.startsWith("/") || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new IllegalArgumentException("对象存储路径不合法");
        }
        Path root = rootDirectory.toAbsolutePath().normalize();
        Path target = root.resolve(bucketToFolder(bucket)).resolve(objectKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法文件路径");
        }
        return target;
    }

    private static String bucketToFolder(String bucket) {
        if (bucket.contains("avatar")) return "avatar";
        if (bucket.contains("cover")) return "cover";
        return "music";
    }

    private static String sha256File(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) >= 0) {
                md.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
