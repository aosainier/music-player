package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AvatarStorageTest {
    private static final String CURRENT = "3a61f61e-9b32-4435-b3f7-cb7540e511f0.jpg";
    private static final String OLD = "e55ba878-1270-4441-9145-0d337bd8dc13.jpg";
    private static final String URL_PREFIX = "/uploads/avatar/";

    /** 合法 PNG 文件头 + 若干数据字节 */
    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    /** 合法 JPEG 文件头（FF D8 FF）+ 若干数据字节 */
    private static final byte[] JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 7, 8, 9};
    /** SVG 文本内容：即使客户端声称 image/* 也必须被魔数校验拒绝 */
    private static final byte[] SVG_BYTES = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes();

    @TempDir
    Path directory;

    private final UserMapper mapper = mock(UserMapper.class);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
    }

    @Test
    void uploadingCurrentImageReusesItsUrlWithoutWritingAnotherFile() throws Exception {
        Files.write(directory.resolve(CURRENT), PNG_BYTES);
        AvatarStorage storage = new AvatarStorage(mapper, directory);

        assertEquals(URL_PREFIX + CURRENT, storage.save(userWithAvatar(URL_PREFIX + CURRENT), image(PNG_BYTES)));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void uploadingDifferentImageUsesNewUrlAndLeavesPreviousFileForCleanup() throws Exception {
        Files.write(directory.resolve(CURRENT), PNG_BYTES);
        when(mapper.update(isNull(), any())).thenReturn(1);
        AvatarStorage storage = new AvatarStorage(mapper, directory);

        String url = storage.save(userWithAvatar(URL_PREFIX + CURRENT), image(JPEG_BYTES));

        assertNotEquals(URL_PREFIX + CURRENT, url);
        assertTrue(url.endsWith(".jpg"));
        assertArrayEquals(JPEG_BYTES, Files.readAllBytes(directory.resolve(url.substring(URL_PREFIX.length()))));
        assertTrue(Files.exists(directory.resolve(CURRENT)));
    }

    @Test
    void svgContentIsRejectedEvenWithImageContentType() {
        AvatarStorage storage = new AvatarStorage(mapper, directory);
        MockMultipartFile svg = new MockMultipartFile(
                "file", "avatar.svg", "image/svg+xml", SVG_BYTES);

        assertThrows(IllegalArgumentException.class, () -> storage.save(userWithAvatar(null), svg));
        verifyNoInteractions(mapper);
    }

    @Test
    void pngContentDerivesPngExtensionIgnoringClientFilename() throws Exception {
        when(mapper.update(isNull(), any())).thenReturn(1);
        AvatarStorage storage = new AvatarStorage(mapper, directory);
        // 客户端文件名伪装成 .txt，扩展名应按魔数识别结果生成
        MockMultipartFile disguised = new MockMultipartFile("file", "avatar.txt", "image/png", PNG_BYTES);

        String url = storage.save(userWithAvatar(null), disguised);

        assertTrue(url.endsWith(".png"));
        assertArrayEquals(PNG_BYTES, Files.readAllBytes(directory.resolve(url.substring(URL_PREFIX.length()))));
    }

    @Test
    void cleanupWaitsAndChecksCurrentReferencesBeforeRemovingUnusedFiles() throws Exception {
        Path current = Files.createFile(directory.resolve(CURRENT));
        Path old = Files.createFile(directory.resolve(OLD));
        Path other = Files.createFile(directory.resolve("default.jpg"));
        AvatarStorage storage = new AvatarStorage(mapper, directory);
        Instant start = Instant.parse("2026-01-01T00:00:00Z");

        when(mapper.selectList(any())).thenReturn(List.of());
        storage.cleanUnused(start);
        storage.cleanUnused(start.plus(Duration.ofHours(23)));
        assertTrue(Files.exists(old));

        when(mapper.selectList(any())).thenReturn(List.of(userWithAvatar("https://example.com" + URL_PREFIX + CURRENT + "?v=1")));
        storage.cleanUnused(start.plus(Duration.ofHours(24)));
        assertFalse(Files.exists(old));
        assertTrue(Files.exists(current));
        assertTrue(Files.exists(other));
    }

    private static User userWithAvatar(String url) {
        User user = new User();
        user.setId(1L);
        user.setAvatar(url);
        return user;
    }

    private static MockMultipartFile image(byte[] contents) {
        return new MockMultipartFile("file", "avatar.png", "image/png", contents);
    }
}
