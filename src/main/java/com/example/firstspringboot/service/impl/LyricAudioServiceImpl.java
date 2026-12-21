package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.utils.LrcUtil;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class LyricAudioServiceImpl implements LyricAudioService {
    public static final String MINIO_PREFIX = "minio://";
    private static final long MAX_LRC_BYTES = 256 * 1024;

    @Resource
    private SongMapper songMapper;
    @Resource
    private LyricProperties props;
    @Autowired(required = false)
    private ObjectProvider<StorageService> storageServiceProvider;

    @Override
    public AudioVersion resolve(Long songId) {
        Song song = songMapper.selectById(songId);
        if (song == null || song.getUrl() == null || song.getUrl().isBlank()) {
            return null;
        }

        String rawUrl = song.getUrl().trim();
        if (rawUrl.startsWith(MINIO_PREFIX)) {
            if (parseMinioLocation(rawUrl) == null) {
                return null;
            }
            return new AudioVersion(null, sha256(rawUrl));
        }

        String url = rawUrl.replace('\\', '/');
        String filename = url.substring(url.lastIndexOf('/') + 1);
        try {
            Path root = Path.of(props.getMusicDir()).toRealPath();
            Path path = root.resolve(filename).toRealPath();
            if (!path.startsWith(root) || !Files.isRegularFile(path)) {
                return null;
            }
            BasicFileAttributes file = Files.readAttributes(path, BasicFileAttributes.class);
            String identity = path + "\n" + file.size() + "\n" + file.lastModifiedTime();
            return new AudioVersion(path, sha256(identity));
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public Optional<String> readSidecarLrc(AudioVersion audio) {
        if (audio == null || audio.path() == null) {
            return Optional.empty();
        }
        Path directory = audio.path().getParent();
        String audioName = audio.path().getFileName().toString();
        int extension = audioName.lastIndexOf('.');
        if (directory == null || extension <= 0) {
            return Optional.empty();
        }

        Path candidate = directory.resolve(audioName.substring(0, extension) + ".lrc");
        try {
            Path path = candidate.toRealPath();
            if (!path.startsWith(directory) || !Files.isRegularFile(path) || Files.size(path) > MAX_LRC_BYTES) {
                return Optional.empty();
            }
            String lrc = Files.readString(path);
            if (lrc.startsWith("\uFEFF")) {
                lrc = lrc.substring(1);
            }
            return LrcUtil.hasTimingsForAllLines(lrc) ? Optional.of(lrc) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    @Override
    public LocalAudio materialize(Long songId, AudioVersion audio) throws IOException {
        if (audio == null) {
            throw new IOException("音频信息缺失");
        }
        if (audio.path() != null) {
            return new LocalAudio(audio.path(), false);
        }
        Song song = songMapper.selectById(songId);
        if (song == null || song.getUrl() == null || song.getUrl().isBlank()) {
            throw new IOException("歌曲不存在或音频地址为空");
        }
        MinioLocation location = parseMinioLocation(song.getUrl().trim());
        if (location == null) {
            throw new IOException("无效的 MinIO 音频地址: " + song.getUrl());
        }
        StorageService storageService = storageServiceProvider == null ? null : storageServiceProvider.getIfAvailable();
        if (storageService == null) {
            throw new IOException("未配置 StorageService，无法读取 MinIO 音频");
        }
        Path tempFile = storageService.downloadToTempFile(location.bucket(), location.objectKey());
        return new LocalAudio(tempFile, true);
    }

    static MinioLocation parseMinioLocation(String rawUrl) {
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
        return new MinioLocation(bucket, objectKey);
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    record MinioLocation(String bucket, String objectKey) {
    }
}
