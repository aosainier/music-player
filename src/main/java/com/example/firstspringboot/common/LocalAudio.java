package com.example.firstspringboot.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 本地音频句柄：包装待使用的音频路径，使用完毕后只清理临时副本，保留原始文件。
 */
@Getter
@AllArgsConstructor
public class LocalAudio implements AutoCloseable {

    /** 音频文件路径，可能是原始文件或临时副本 */
    private final Path path;

    /** 是否为临时副本；为 true 时关闭才会删除文件 */
    private final boolean temporary;

    @Override
    public void close() {
        if (temporary && path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // 临时文件清理失败不掩盖主流程结果。
            }
        }
    }
}
