package com.example.firstspringboot.common;

/**
 * 歌词来源标记。目前只有 manual：人工核验的完整歌词，
 * 是唯一的可信参考词来源（见 LyricGenerationService#trustedReference）。
 */
public final class LyricSourceRank {

    /** 人工核验歌词，唯一可信来源 */
    public static final String MANUAL = "manual";

    private LyricSourceRank() {
    }
}
