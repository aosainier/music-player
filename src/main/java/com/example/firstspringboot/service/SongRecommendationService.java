package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.ThemeSearchVO;

import java.util.List;

public interface SongRecommendationService {

    List<SongRecommendationVO> daily(Long userId, int limit);

    List<SongRecommendationVO> similar(long songId, String strategy, int limit);

    ThemeSearchVO searchTheme(String query, int limit);
}
