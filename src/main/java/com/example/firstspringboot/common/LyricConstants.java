package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 歌词模块共用常量：歌词来源、任务状态与编辑页路由。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LyricConstants {

    /** 人工核验的完整歌词，可作为可信参考词。 */
    public static final String MANUAL = "manual";

    /** 歌词任务状态：歌词已就绪。 */
    public static final String READY = "ready";

    /** 歌词任务状态：待人工复核。 */
    public static final String REVIEW = "review";

    /** 创作者歌词编辑页路由模板。 */
    public static final String EDITOR_ROUTE = "/creator/songs/{songId}/lyric-editor";
}
