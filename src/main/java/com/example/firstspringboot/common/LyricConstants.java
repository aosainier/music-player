package com.example.firstspringboot.common;

public class LyricConstants {

    /** 人工核验的完整歌词，可作为可信参考词。 */
    public static final String MANUAL = "manual";

    public static final String READY = "ready";
    public static final String REVIEW = "review";
    public static final String EDITOR_ROUTE = "/creator/songs/{songId}/lyric-editor";

    private LyricConstants() {
    }
}
