package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 主题搜索识别的意图和推荐歌曲
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ThemeSearchVO {

    private String title;

    private Intent intent;

    private List<SongRecommendationVO> songs;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Intent {

        private String language;

        private String tempo;

        private String scene;

        private String mood;
    }
}
