package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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
class AvatarStorage {
    private static final String URL_PREFIX = "/uploads/avatar/";
    private static final Pattern MANAGED_NAME = Pattern.compile(
            "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.[a-z0-9]{1,12}", Pattern.CASE_INSENSITIVE);
    private static final Duration CLEANUP_GRACE = Duration.ofHours(24);

    private final UserMapper userMapper;
    private final Path directory;
    private final Map<Path, Instant> unreferencedSince = new HashMap<>();

    @Autowired
    AvatarStorage(UserMapper userMapper) {
        this(userMapper, Path.of("uploads", "avatar"));
    }

    AvatarStorage(UserMapper userMapper, Path directory) {
        this.userMapper = userMapper;
        this.directory = directory;
    }

    /** JPEG 文件头：FF D8 FF */
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    /** PNG 文件头：89 50 4E 47 0D 0A 1A 0A */
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    /**
     * 按文件魔数识别图片类型，扩展名以识别结果为准，不采信客户端文件名。
     * 仅放行 JPEG/PNG/WebP，杜绝 SVG/HTML 等可执行内容伪装图片后
     * 经 /uploads 静态直出形成存储型 XSS。
     */
    static String imageExtension(byte[] contents) {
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
        String extension = imageExtension(contents);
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
