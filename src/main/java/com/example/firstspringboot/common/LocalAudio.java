package com.example.firstspringboot.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 本地音频使用完毕后只清理临时副本，保留原始文件。 */
@Getter
@AllArgsConstructor
public class LocalAudio implements AutoCloseable {

    private Path path;

    private boolean temporary;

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
