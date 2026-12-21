package com.example.firstspringboot.enums;

import java.util.Locale;

/**
 * 普通图片上传分类：对应不同的存储桶或本地子目录。
 */
public enum ImageCategory {
    AVATAR("avatar"),
    COVER("cover");

    private final String folder;

    ImageCategory(String folder) {
        this.folder = folder;
    }

    public String folder() {
        return folder;
    }

    public static ImageCategory from(String raw) {
        if (raw == null || raw.isBlank()) {
            return COVER;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "avatar" -> AVATAR;
            case "cover" -> COVER;
            default -> throw new IllegalArgumentException("上传分类仅支持 avatar 或 cover");
        };
    }
}
