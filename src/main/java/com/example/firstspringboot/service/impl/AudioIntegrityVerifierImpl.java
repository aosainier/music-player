package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.AudioIntegrityVerifier;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.audio.AudioHeader;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Locale;

/**
 * 基于文件头魔数与 jaudiotagger 解析器的音频完整性校验器。
 */
@Component("defaultAudioIntegrityVerifier")
public class AudioIntegrityVerifierImpl implements AudioIntegrityVerifier {

    @Override
    public void validateHeader(byte[] head, String expectedExtension) {
        String ext = normalizeExt(expectedExtension);
        if (head == null || head.length < 4) {
            throw new IllegalArgumentException("音频文件头与格式不匹配，请上传真实的 mp3/flac/wav 音频");
        }
        boolean matched = switch (ext) {
            case "mp3" -> isMp3Header(head);
            case "flac" -> isFlacHeader(head);
            case "wav" -> isWavHeader(head);
            default -> false;
        };
        if (!matched) {
            throw new IllegalArgumentException("音频文件头与格式不匹配，请上传真实的 mp3/flac/wav 音频");
        }
    }

    @Override
    public void validateParseable(Path localFile, String expectedExtension) {
        if (localFile == null) {
            throw new IllegalArgumentException("音频文件损坏或无法解析，请重新上传");
        }
        try {
            AudioFile audioFile = AudioFileIO.read(localFile.toFile());
            AudioHeader header = audioFile == null ? null : audioFile.getAudioHeader();
            if (header == null || header.getTrackLength() < 0) {
                throw new IllegalArgumentException("音频文件损坏或无法解析，请重新上传");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("音频文件损坏或无法解析，请重新上传", e);
        }
    }

    private static boolean isMp3Header(byte[] head) {
        // ID3v2 标签头: "ID3"
        if (head.length >= 3 && head[0] == 'I' && head[1] == 'D' && head[2] == '3') {
            return true;
        }
        // MPEG Audio Frame Sync: 前 11 位全为 1 (0xFF, 0xE0+)
        return (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0;
    }

    private static boolean isFlacHeader(byte[] head) {
        return head.length >= 4
                && head[0] == 'f' && head[1] == 'L' && head[2] == 'a' && head[3] == 'C';
    }

    private static boolean isWavHeader(byte[] head) {
        return head.length >= 12
                && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'A' && head[10] == 'V' && head[11] == 'E';
    }

    private static String normalizeExt(String ext) {
        return ext == null ? "" : ext.trim().toLowerCase(Locale.ROOT);
    }
}
