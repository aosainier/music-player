package com.example.firstspringboot.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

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
