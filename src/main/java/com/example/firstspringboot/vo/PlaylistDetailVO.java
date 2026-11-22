package com.example.firstspringboot.vo;

import lombok.Data;

import java.util.List;

/**
 * 歌单详情 VO（含歌曲列表）
 */
@Data
public class PlaylistDetailVO {

    /**
     * 歌单ID
     */
    private Long id;

    /**
     * 歌单名
     */
    private String name;

    /**
     * 封面地址
     */
    private String cover;

    /**
     * 简介
     */
    private String description;

    /**
     * 歌曲列表（按歌单内 sort 排序）
     */
    private List<SongVO> songs;
}
