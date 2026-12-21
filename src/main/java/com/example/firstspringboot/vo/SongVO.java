package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.Song;
import lombok.Data;

/**
 * 歌曲信息 VO（列表/详情/排行榜通用）
 */
@Data
public class SongVO {

    /**
     * 歌曲ID
     */
    private Long id;

    /**
     * 歌名
     */
    private String name;

    /**
     * 歌手
     */
    private String artist;

    /**
     * 专辑
     */
    private String album;

    /**
     * 曲风
     */
    private String genre;

    /**
     * 封面地址
     */
    private String cover;

    /**
     * 音频地址
     */
    private String url;

    /**
     * 时长（秒），null 表示未知
     */
    private Integer duration;

    /**
     * 播放次数
     */
    private Long playCount;

    /**
     * 实体转 VO
     */
    public static SongVO from(Song song) {
        SongVO vo = new SongVO();
        vo.setId(song.getId());
        vo.setName(song.getName());
        vo.setArtist(song.getArtist());
        vo.setAlbum(song.getAlbum());
        vo.setGenre(song.getGenre());
        vo.setCover(song.getCover());
        vo.setUrl(song.getUrl());
        vo.setDuration(song.getDuration());
        vo.setPlayCount(song.getPlayCount());
        return vo;
    }
}
