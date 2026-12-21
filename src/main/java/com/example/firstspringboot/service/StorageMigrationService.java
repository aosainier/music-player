package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.StorageService.StorageObjectStat;
import com.example.firstspringboot.service.impl.LyricAudioServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * 历史本地文件分批迁移与回滚清单服务：
 * - 按批扫描历史 /uploads/avatar、/uploads/cover、/uploads/music 引用；
 * - 逐个复制至目标桶，核对实测大小与 SHA-256 摘要；
 * - 在更新数据库引用前将完整映射写入 JSON 回滚清单；
 * - 支持按清单条件回滚数据库引用。
 */
@Service
@RequiredArgsConstructor
public class StorageMigrationService {

    private static final String AVATAR_PREFIX = "/uploads/avatar/";
    private static final String COVER_PREFIX = "/uploads/cover/";
    private static final String MUSIC_PREFIX = "/uploads/music/";

    private final UserMapper userMapper;
    private final SongMapper songMapper;
    private final StorageService storageService;
    private final MinioProperties minioProperties;
    private final ObjectMapper objectMapper;

    public MigrationReport migrateLegacyAssets(MigrationOptions options) throws IOException {
        Path uploadsRoot = options.uploadsRoot().toAbsolutePath().normalize();
        if (options.manifestOutputPath() == null) {
            throw new IllegalArgumentException("必须指定新的回滚清单路径");
        }
        Path manifestPath = options.manifestOutputPath().toAbsolutePath().normalize();
        if (!Files.isDirectory(uploadsRoot)) {
            throw new IOException("历史上传目录不存在: " + uploadsRoot);
        }
        if (Files.exists(manifestPath)) {
            throw new IOException("回滚清单已存在，请为本次迁移指定新文件: " + manifestPath);
        }
        int batchSize = Math.max(1, options.batchSize());
        List<MigrationMappingEntry> manifest = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        prepareAvatars(uploadsRoot, batchSize, manifest, errors);
        prepareCovers(uploadsRoot, batchSize, manifest, errors);
        prepareAudios(uploadsRoot, batchSize, manifest, errors);
        writeManifest(manifestPath, manifest);

        int avatarsMigrated = 0;
        int coversMigrated = 0;
        int audiosMigrated = 0;
        for (MigrationMappingEntry entry : manifest) {
            try {
                if (updateReference(entry, entry.oldRef(), entry.newRef()) != 1) {
                    errors.add(entry.entityType() + "#" + entry.entityId() + ": 引用已变化，跳过更新");
                    continue;
                }
                switch (entry.entityType()) {
                    case "USER_AVATAR" -> avatarsMigrated += 1;
                    case "SONG_COVER" -> coversMigrated += 1;
                    case "SONG_AUDIO" -> audiosMigrated += 1;
                    default -> throw new IllegalArgumentException("未知迁移实体类型: " + entry.entityType());
                }
            } catch (RuntimeException e) {
                errors.add(entry.entityType() + "#" + entry.entityId() + ": " + e.getMessage());
            }
        }

        return new MigrationReport(avatarsMigrated, coversMigrated, audiosMigrated, manifest.size(),
                List.copyOf(errors));
    }

    public RollbackReport rollback(Path manifestPath) throws IOException {
        List<MigrationMappingEntry> entries = objectMapper.readValue(
                manifestPath.toFile(), new TypeReference<>() {});
        int restored = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        for (MigrationMappingEntry entry : entries) {
            try {
                int updated = updateReference(entry, entry.newRef(), entry.oldRef());
                if (updated == 1) {
                    restored += 1;
                } else {
                    skipped += 1;
                }
            } catch (RuntimeException e) {
                errors.add(entry.entityType() + "#" + entry.entityId() + ": " + e.getMessage());
            }
        }
        return new RollbackReport(entries.size(), restored, skipped, List.copyOf(errors));
    }

    private int updateReference(MigrationMappingEntry entry, String expected, String replacement) {
        return switch (entry.entityType()) {
            case "USER_AVATAR" -> userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, entry.entityId())
                    .eq(User::getAvatar, expected)
                    .set(User::getAvatar, replacement));
            case "SONG_COVER" -> songMapper.update(null, new LambdaUpdateWrapper<Song>()
                    .eq(Song::getId, entry.entityId())
                    .eq(Song::getCover, expected)
                    .set(Song::getCover, replacement));
            case "SONG_AUDIO" -> songMapper.update(null, new LambdaUpdateWrapper<Song>()
                    .eq(Song::getId, entry.entityId())
                    .eq(Song::getUrl, expected)
                    .set(Song::getUrl, replacement));
            default -> throw new IllegalArgumentException("未知迁移实体类型: " + entry.entityType());
        };
    }

    private void prepareAvatars(Path uploadsRoot, int batchSize,
                               List<MigrationMappingEntry> manifest, List<String> errors) {
        String bucket = minioProperties.getBuckets().getAvatar();
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .likeRight(User::getAvatar, AVATAR_PREFIX)
                .orderByAsc(User::getId));
        for (int i = 0; i < users.size(); i += batchSize) {
            List<User> batch = users.subList(i, Math.min(users.size(), i + batchSize));
            for (User user : batch) {
                try {
                    String oldRef = user.getAvatar();
                    String fileName = safeRelativeName(oldRef, AVATAR_PREFIX);
                    Path localFile = resolveLocalFile(uploadsRoot.resolve("avatar"), fileName);
                    String sha256 = sha256(localFile);
                    String targetKey = "legacy/" + sha256 + "/" + fileName;
                    copyAndVerify(localFile, bucket, targetKey, guessContentType(fileName), sha256);
                    long size = Files.size(localFile);
                    String newRef = storageService.buildPublicUrl(bucket, targetKey);
                    manifest.add(new MigrationMappingEntry("USER_AVATAR", user.getId(), oldRef, newRef,
                            bucket, targetKey, size, sha256, Instant.now()));
                } catch (Exception e) {
                    errors.add("USER_AVATAR#" + user.getId() + ": " + e.getMessage());
                }
            }
        }
    }

    private void prepareCovers(Path uploadsRoot, int batchSize,
                              List<MigrationMappingEntry> manifest, List<String> errors) {
        String bucket = minioProperties.getBuckets().getCover();
        List<Song> songs = songMapper.selectList(new LambdaQueryWrapper<Song>()
                .likeRight(Song::getCover, COVER_PREFIX)
                .orderByAsc(Song::getId));
        for (int i = 0; i < songs.size(); i += batchSize) {
            List<Song> batch = songs.subList(i, Math.min(songs.size(), i + batchSize));
            for (Song song : batch) {
                try {
                    String oldRef = song.getCover();
                    String fileName = safeRelativeName(oldRef, COVER_PREFIX);
                    Path localFile = resolveLocalFile(uploadsRoot.resolve("cover"), fileName);
                    String sha256 = sha256(localFile);
                    String targetKey = "legacy/" + sha256 + "/" + fileName;
                    copyAndVerify(localFile, bucket, targetKey, guessContentType(fileName), sha256);
                    long size = Files.size(localFile);
                    String newRef = storageService.buildPublicUrl(bucket, targetKey);
                    manifest.add(new MigrationMappingEntry("SONG_COVER", song.getId(), oldRef, newRef,
                            bucket, targetKey, size, sha256, Instant.now()));
                } catch (Exception e) {
                    errors.add("SONG_COVER#" + song.getId() + ": " + e.getMessage());
                }
            }
        }
    }

    private void prepareAudios(Path uploadsRoot, int batchSize,
                              List<MigrationMappingEntry> manifest, List<String> errors) {
        String bucket = minioProperties.getBuckets().getAudio();
        List<Song> songs = songMapper.selectList(new LambdaQueryWrapper<Song>()
                .likeRight(Song::getUrl, MUSIC_PREFIX)
                .orderByAsc(Song::getId));
        for (int i = 0; i < songs.size(); i += batchSize) {
            List<Song> batch = songs.subList(i, Math.min(songs.size(), i + batchSize));
            for (Song song : batch) {
                try {
                    String oldRef = song.getUrl();
                    String fileName = safeRelativeName(oldRef, MUSIC_PREFIX);
                    Path localFile = resolveLocalFile(uploadsRoot.resolve("music"), fileName);
                    String sha256 = sha256(localFile);
                    String targetKey = "legacy/" + sha256 + "/" + fileName;
                    copyAndVerify(localFile, bucket, targetKey, guessContentType(fileName), sha256);
                    long size = Files.size(localFile);
                    String newRef = LyricAudioServiceImpl.MINIO_PREFIX + bucket + "/" + targetKey;
                    manifest.add(new MigrationMappingEntry("SONG_AUDIO", song.getId(), oldRef, newRef,
                            bucket, targetKey, size, sha256, Instant.now()));
                } catch (Exception e) {
                    errors.add("SONG_AUDIO#" + song.getId() + ": " + e.getMessage());
                }
            }
        }
    }

    private void copyAndVerify(Path localFile, String bucket, String targetKey, String contentType,
                               String expectedSha)
            throws IOException {
        long expectedSize = Files.size(localFile);
        storageService.putLocalFile(bucket, targetKey, localFile, contentType);

        StorageObjectStat stat = storageService.statObject(bucket, targetKey);
        if (stat == null || stat.size() != expectedSize) {
            throw new IOException("迁移后对象大小不一致: " + bucket + "/" + targetKey);
        }
        Path temp = storageService.downloadToTempFile(bucket, targetKey);
        try {
            String actualSha = sha256(temp);
            if (!expectedSha.equals(actualSha)) {
                throw new IOException("迁移后对象 SHA-256 校验不一致: " + bucket + "/" + targetKey);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void writeManifest(Path outputPath, List<MigrationMappingEntry> manifest) throws IOException {
        byte[] json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest);
        Files.createDirectories(outputPath.getParent());
        try (FileChannel channel = FileChannel.open(outputPath, StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE)) {
            ByteBuffer content = ByteBuffer.wrap(json);
            while (content.hasRemaining()) {
                channel.write(content);
            }
            channel.force(true);
        }
    }

    private static String safeRelativeName(String url, String prefix) {
        String name = url.substring(prefix.length()).trim();
        if (name.isEmpty() || name.startsWith("/") || name.contains("..") || name.contains("\\")) {
            throw new IllegalArgumentException("历史引用路径不合法: " + url);
        }
        return name;
    }

    private static Path resolveLocalFile(Path folder, String relativeName) {
        Path base = folder.toAbsolutePath().normalize();
        Path resolved = base.resolve(relativeName).normalize();
        if (!resolved.startsWith(base)) {
            throw new IllegalArgumentException("文件路径越界: " + relativeName);
        }
        return resolved;
    }

    private static String guessContentType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".wav")) return "audio/wav";
        return "application/octet-stream";
    }

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record MigrationOptions(Path uploadsRoot, int batchSize, Path manifestOutputPath) {
    }

    public record MigrationMappingEntry(
            String entityType,
            Long entityId,
            String oldRef,
            String newRef,
            String bucket,
            String objectKey,
            long size,
            String sha256,
            Instant migratedAt
    ) {
    }

    public record MigrationReport(
            int avatarsMigrated,
            int coversMigrated,
            int audiosMigrated,
            int totalManifestEntries,
            List<String> errors
    ) {
    }

    public record RollbackReport(
            int totalEntries,
            int restored,
            int skipped,
            List<String> errors
    ) {
    }
}
