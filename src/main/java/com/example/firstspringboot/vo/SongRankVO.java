package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 歌曲信息及本榜单的热度。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongRankVO {

    /**
     * 歌曲字段在排行榜响应中与热度字段同层。
     */
    @JsonUnwrapped
    private SongVO song;

    private double heat;
}
