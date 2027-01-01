package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 推荐歌曲及推荐理由、评分
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongRecommendationVO {

    private SongVO song;

    private String reason;

    private double score;
}
