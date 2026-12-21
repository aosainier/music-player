package com.example.firstspringboot.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** 定位歌曲音频（兼容本地磁盘与 MinIO 对象），并读取随本地音频提供的歌词文件。 */
public interface LyricAudioService {

    /** 按歌曲 ID 定位音频及其版本，文件不存在或地址无效时返回 null。 */
    AudioVersion resolve(Long songId);

    /** 读取与音频同目录、同名且时间戳格式有效的 LRC（仅本地音频支持）。 */
    Optional<String> readSidecarLrc(AudioVersion audio);

    /** 将音频物化为可供 FFmpeg/Python 读取的本地路径；远程对象使用完毕后自动删除临时文件。 */
    default LocalAudio materialize(Long songId, AudioVersion audio) throws IOException {
        return new LocalAudio(audio.path(), false);
    }

    record AudioVersion(Path path, String version) {
    }

    record LocalAudio(Path path, boolean temporary) implements AutoCloseable {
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
}
