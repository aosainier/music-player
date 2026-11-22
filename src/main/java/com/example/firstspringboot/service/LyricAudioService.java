package com.example.firstspringboot.service;

import java.nio.file.Path;
import java.util.Optional;

/** 定位歌曲的本地音频，并读取随音频提供的歌词文件。 */
public interface LyricAudioService {

    /** 按歌曲 ID 定位音频及其版本，文件不存在时返回 null。 */
    AudioVersion resolve(Long songId);

    /** 读取与音频同目录、同名且时间戳格式有效的 LRC。 */
    Optional<String> readSidecarLrc(AudioVersion audio);

    record AudioVersion(Path path, String version) {
    }
}
