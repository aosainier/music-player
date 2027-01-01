package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.utils.StorageFileValidator;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Component
@NoArgsConstructor
@AllArgsConstructor
class AvatarStorage {
    private static final String URL_PREFIX = "/uploads/avatar/";
    private static final Pattern MANAGED_NAME = Pattern.compile(
            "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.[a-z0-9]{1,12}", Pattern.CASE_INSENSITIVE);
    private static final Duration CLEANUP_GRACE = Duration.ofHours(24);

    @Resource
    private UserMapper userMapper;

    private Path directory = Path.of("uploads", "avatar");
    private final Map<Path, Instant> unreferencedSince = new HashMap<>();

    synchronized String save(User user, MultipartFile file) throws IOException {
        byte[] contents = file.getBytes();
        String currentName = managedName(user.getAvatar());
        if (currentName != null && Files.isRegularFile(directory.resolve(currentName), LinkOption.NOFOLLOW_LINKS)) {
            try (InputStream current = Files.newInputStream(directory.resolve(currentName), LinkOption.NOFOLLOW_LINKS)) {
                if (Arrays.equals(contents, current.readNBytes(contents.length + 1))) {
                    return user.getAvatar();
                }
            }
        }

        Files.createDirectories(directory);
        String extension = StorageFileValidator.imageExtension(contents);
        String fileName = UUID.randomUUID() + "." + extension;
        Files.write(directory.resolve(fileName), contents, StandardOpenOption.CREATE_NEW);
        String avatarUrl = URL_PREFIX + fileName;
        if (userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getAvatar, avatarUrl)) == 0) {
            throw new BusinessException("用户不存在");
        }
        return avatarUrl;
    }

    void requireAvailable(String avatarUrl) {
        String name = managedName(avatarUrl);
        if (name != null && URI.create(avatarUrl).getAuthority() == null
                && !Files.isRegularFile(directory.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException("头像文件已失效，请重新上传");
        }
    }

    void markReferenced(String avatarUrl) {
        String name = managedName(avatarUrl);
        if (name != null) {
            unreferencedSince.remove(directory.resolve(name));
        }
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
    void cleanUnused() {
        cleanUnused(Instant.now());
    }

    synchronized void cleanUnused(Instant now) {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            unreferencedSince.clear();
            return;
        }
        Set<String> referenced = new HashSet<>();
        for (User user : userMapper.selectList(new LambdaQueryWrapper<User>()
                .select(User::getAvatar).isNotNull(User::getAvatar))) {
            String name = managedName(user.getAvatar());
            if (name != null) {
                referenced.add(name.toLowerCase(Locale.ROOT));
            }
        }

        Set<Path> unused = new HashSet<>();
        try (var entries = Files.newDirectoryStream(directory)) {
            for (Path path : entries) {
                String name = path.getFileName().toString();
                if (!MANAGED_NAME.matcher(name).matches()
                        || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                        || referenced.contains(name.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                Instant firstSeen = unreferencedSince.computeIfAbsent(path, ignored -> now);
                if (now.isBefore(firstSeen.plus(CLEANUP_GRACE))) {
                    unused.add(path);
                    continue;
                }
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    unused.add(path);
                    log.warn("清理旧头像失败 {}", name, e);
                }
            }
            unreferencedSince.keySet().retainAll(unused);
        } catch (IOException e) {
            log.warn("扫描头像目录失败", e);
        }
    }

    private static String managedName(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            String path = URI.create(url).normalize().getPath();
            if (path != null && !path.startsWith("/")) {
                path = "/" + path;
            }
            if (path != null && path.regionMatches(true, 0, URL_PREFIX, 0, URL_PREFIX.length())) {
                String name = path.substring(URL_PREFIX.length());
                if (MANAGED_NAME.matcher(name).matches()) {
                    return name;
                }
            }
        } catch (IllegalArgumentException ignored) {
            // 个人资料也允许填写外部头像地址。
        }
        return null;
    }
}
