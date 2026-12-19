package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** 歌曲信息及本榜单的热度。 */
public record SongRankVO(@JsonUnwrapped SongVO song, double heat) {
}
