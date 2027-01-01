package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LegacyAudioService;
import com.example.firstspringboot.utils.AudioUrlUtil;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

@Service("legacyAudioService")
public class LegacyAudioServiceImpl implements LegacyAudioService {

    @jakarta.annotation.Resource
    private SongMapper songMapper;

    @jakarta.annotation.Resource
    private LyricProperties lyricProperties;

    @Override
    public Optional<Resource> findPublicAudio(String objectPath) {
        String rawUrl = AudioUrlUtil.PUBLIC_PREFIX + objectPath;
        String encodedUrl = UriUtils.encodePath(rawUrl, StandardCharsets.UTF_8);
        var query = SongVisibilityUtil.publicQuery().and(paths -> paths.eq(Song::getUrl, rawUrl)
                .or().eq(Song::getUrl, encodedUrl));
        if (!songMapper.exists(query)) {
            return Optional.empty();
        }
        return findFile(objectPath);
    }

    @Override
    public Optional<Resource> findPreviewAudio(Long songId) {
        Song song = songMapper.selectById(songId);
        String url = song == null ? null : song.getUrl();
        if (!AudioUrlUtil.isLegacyUrl(url)) {
            return Optional.empty();
        }
        String objectPath = url.substring(AudioUrlUtil.PUBLIC_PREFIX.length());
        Optional<Resource> literalFile = findFile(objectPath);
        if (literalFile.isPresent()) {
            return literalFile;
        }
        try {
            return findFile(UriUtils.decode(objectPath, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private Optional<Resource> findFile(String objectPath) {
        if (!objectPath.startsWith("/") || objectPath.length() == 1 || objectPath.contains("\\")) {
            return Optional.empty();
        }
        try {
            Path root = Path.of(lyricProperties.getMusicDir()).toRealPath();
            Path file = root.resolve(objectPath.substring(1)).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                return Optional.empty();
            }
            Path realFile = file.toRealPath();
            return realFile.startsWith(root) ? Optional.of(new FileSystemResource(realFile)) : Optional.empty();
        } catch (IOException | InvalidPathException e) {
            return Optional.empty();
        }
    }
}
