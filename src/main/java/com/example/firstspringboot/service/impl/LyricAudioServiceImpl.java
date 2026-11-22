package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.utils.LrcUtil;
import jakarta.annotation.Resource;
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
    private static final long MAX_LRC_BYTES = 256 * 1024;

    @Resource
    private SongMapper songMapper;
    @Resource
    private LyricProperties props;

    @Override
    public AudioVersion resolve(Long songId) {
        Song song = songMapper.selectById(songId);
        if (song == null || song.getUrl() == null || song.getUrl().isBlank()) {
            return null;
        }

        String url = song.getUrl().replace('\\', '/');
        String filename = url.substring(url.lastIndexOf('/') + 1);
        try {
            Path root = Path.of(props.getMusicDir()).toRealPath();
            Path path = root.resolve(filename).toRealPath();
            if (!path.startsWith(root) || !Files.isRegularFile(path)) {
                return null;
            }
            BasicFileAttributes file = Files.readAttributes(path, BasicFileAttributes.class);
            String identity = path + "\n" + file.size() + "\n" + file.lastModifiedTime();
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return new AudioVersion(path, HexFormat.of().formatHex(hash));
        } catch (IOException e) {
            return null;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Optional<String> readSidecarLrc(AudioVersion audio) {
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
}
