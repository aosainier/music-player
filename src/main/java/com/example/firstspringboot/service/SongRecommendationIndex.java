package com.example.firstspringboot.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class SongRecommendationIndex {
    static final String ITEM_CF = "recommend:itemcf:v1";
    static final String SEMANTIC = "recommend:semantic:v1";
    private static final int MAX_NEIGHBORS = 100;
    private static final int MAX_PAYLOAD_LENGTH = 32_768;

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    Map<Long, Map<Long, Double>> neighbors(String key, List<Long> songIds) {
        if (songIds.isEmpty()) {
            return Map.of();
        }
        List<String> fields = songIds.stream().map(String::valueOf).toList();
        List<String> rows;
        try {
            rows = redisTemplate.<String, String>opsForHash().multiGet(key, fields);
        } catch (DataAccessException failure) {
            log.debug("推荐索引读取失败 {}", key, failure);
            return Map.of();
        }
        if (rows == null) {
            return Map.of();
        }
        Map<Long, Map<Long, Double>> neighbors = new HashMap<>();
        for (int i = 0; i < Math.min(songIds.size(), rows.size()); i++) {
            Map<Long, Double> row = decode(rows.get(i), songIds.get(i));
            if (!row.isEmpty()) {
                neighbors.put(songIds.get(i), row);
            }
        }
        return neighbors;
    }

    private Map<Long, Double> decode(String payload, long seed) {
        if (payload == null || payload.length() > MAX_PAYLOAD_LENGTH) {
            return Map.of();
        }
        try {
            JsonNode entries = objectMapper.readTree(payload);
            if (entries == null || !entries.isArray()) {
                return Map.of();
            }
            Map<Long, Double> neighbors = new HashMap<>();
            for (int i = 0; i < Math.min(entries.size(), MAX_NEIGHBORS); i++) {
                JsonNode entry = entries.get(i);
                long songId = entry.path("songId").asLong();
                double score = entry.path("score").asDouble();
                if (songId > 0 && songId != seed && Double.isFinite(score) && score > 0 && score <= 1) {
                    neighbors.merge(songId, score, Math::max);
                }
            }
            return neighbors;
        } catch (JsonProcessingException failure) {
            log.debug("忽略无法解析的推荐索引记录，歌曲 {}", seed);
            return Map.of();
        }
    }
}
