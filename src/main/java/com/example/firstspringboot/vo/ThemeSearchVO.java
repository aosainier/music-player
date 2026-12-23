package com.example.firstspringboot.vo;

import java.util.List;

public record ThemeSearchVO(String title, Intent intent, List<SongRecommendationVO> songs) {
    public record Intent(String language, String tempo, String scene, String mood) {
    }
}
