package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.LyricVO;

public interface LyricService {

    /** 公开入口仅允许读取已发布且可见歌曲的歌词。 */
    LyricVO getPublicLyric(Long songId);

    /** 公开入口刷新前先检查歌曲可见性。 */
    LyricVO refreshPublicLyric(Long songId, boolean force);

    /**
     * 查询指定歌曲的歌词和发布状态。缺少可发布歌词时，若生成已启用且满足入队条件，
     * 本次查询可能提交后台任务。可用歌词和处理状态见 {@link LyricVO}。
     */
    LyricVO getLyricBySongId(Long songId);

    /**
     * 为没有数据库 ID 的歌曲按歌名和可选歌手查询。仅在唯一匹配时读取该歌曲的歌词，
     * 无匹配或有多条匹配时返回空歌词，歌曲 ID 为 {@code null}。
     */
    LyricVO getLyricByName(String name, String artist);

    /**
     * 清除当前版本的缓存并读取歌词。
     *
     * @param force 冷却结束后重新提交失败任务，歌词仍须通过发布条件
     */
    LyricVO refreshLyric(Long songId, boolean force);
}
