package com.example.firstspringboot.service;

import com.example.firstspringboot.common.LocalAudio;
import com.example.firstspringboot.dto.AudioVersionDTO;

import java.io.IOException;
import java.util.Optional;

/** 定位歌曲音频（兼容本地磁盘与 MinIO 对象），并读取随本地音频提供的歌词文件。 */
public interface LyricAudioService {

    /** 按歌曲 ID 定位音频及其版本，文件不存在或地址无效时返回 null。 */
    AudioVersionDTO resolve(Long songId);

    /** 读取与音频同目录、同名且时间戳格式有效的 LRC（仅本地音频支持）。 */
    Optional<String> readSidecarLrc(AudioVersionDTO audio);

    /** 将音频物化为可供 FFmpeg/Python 读取的本地路径；远程对象使用完毕后自动删除临时文件。 */
    LocalAudio materialize(Long songId, AudioVersionDTO audio) throws IOException;
}
