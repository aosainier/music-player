package com.example.firstspringboot.utils;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;

import java.io.File;

/**
 * 从 MP3 的 ID3 标签里读取内嵌歌词（USLT / lyrics）
 */
public final class Id3LyricParser {

    private Id3LyricParser() {
    }

    /**
     * 读取内嵌歌词，读不到返回 null
     */
    public static String readLyrics(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try {
            AudioFile audioFile = AudioFileIO.read(file);
            Tag tag = audioFile.getTag();
            if (tag == null) {
                return null;
            }
            // USLT（未同步歌词）在 jaudiotagger 里映射为 LYRICS
            String lyrics = tag.getFirst(FieldKey.LYRICS);
            if (lyrics == null || lyrics.isBlank()) {
                return null;
            }
            // 去掉常见的 "eng||" 等语言前缀
            lyrics = lyrics.replaceAll("^[a-zA-Z]{2,3}\\|\\|", "").trim();
            return lyrics.isEmpty() ? null : lyrics;
        } catch (Exception e) {
            // 非 MP3 或没有标签，交给下一级处理
            return null;
        }
    }

    /**
     * 读取内嵌封面（APIC 帧），读不到返回 null
     */
    public static CoverImage readCover(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try {
            Tag tag = AudioFileIO.read(file).getTag();
            if (tag == null) {
                return null;
            }
            Artwork art = tag.getFirstArtwork();
            if (art == null || art.getBinaryData() == null || art.getBinaryData().length == 0) {
                return null;
            }
            String ext = art.getMimeType() != null && art.getMimeType().toLowerCase().contains("png") ? "png" : "jpg";
            return new CoverImage(art.getBinaryData(), ext);
        } catch (Exception e) {
            // 没有 APIC 帧或非 MP3，走 404 由前端回退默认图
            return null;
        }
    }

    /** 内嵌封面：图片字节 + 扩展名 */
    public record CoverImage(byte[] data, String ext) {
    }
}
