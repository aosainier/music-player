package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.LyricVO;

public interface LyricService {

    LyricVO getLyricBySongId(Long songId);

    /**
     * 按歌名兜底：无数据库 id 的歌曲（如搜索页结果）按歌名/歌手匹配 song 表
     */
    LyricVO getLyricByName(String name, String artist);

    /**
     * 清除当前版本的缓存并读取歌词。
     *
     * @param force 冷却结束后重新提交失败任务，歌词仍须通过发布条件
     */
    LyricVO refreshLyric(Long songId, boolean force);
}
