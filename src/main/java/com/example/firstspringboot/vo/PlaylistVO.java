package com.example.firstspringboot.vo;

import lombok.Data;

/**
 * 歌单 VO（歌单列表项）
 */
@Data
public class PlaylistVO {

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
     * 歌曲数
     */
    private Long songCount;
}
