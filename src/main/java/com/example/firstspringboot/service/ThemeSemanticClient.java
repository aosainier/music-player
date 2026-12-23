package com.example.firstspringboot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class ThemeSemanticClient {
    private final ObjectMapper mapper;
    private final String endpoint;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build();

    public ThemeSemanticClient(ObjectMapper mapper,
                               @Value("${recommendation.semantic-url:${RECOMMENDATION_SEMANTIC_URL:}}") String endpoint) {
        this.mapper = mapper;
        this.endpoint = endpoint;
    }

    Map<Long, Double> search(String query, int limit) {
        if (endpoint.isBlank()) return Map.of();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(4))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            mapper.writeValueAsString(Map.of("query", query, "limit", limit))))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body().length() > 128_000) return Map.of();
            JsonNode items = mapper.readTree(response.body()).path("items");
            if (!items.isArray()) return Map.of();
            Map<Long, Double> scores = new HashMap<>();
            for (int i = 0; i < Math.min(limit, items.size()); i++) {
                JsonNode item = items.get(i);
                JsonNode id = item.path("songId");
                JsonNode score = item.path("score");
                if (id.isIntegralNumber() && id.canConvertToLong() && id.asLong() > 0
                        && score.isNumber() && Double.isFinite(score.asDouble())
                        && score.asDouble() > 0 && score.asDouble() <= 1) {
                    scores.merge(id.asLong(), score.asDouble(), Math::max);
                }
            }
            return scores;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Map.of();
        } catch (IOException | IllegalArgumentException unavailable) {
            log.debug("主题语义检索不可用，使用本地曲库线索");
            return Map.of();
        }
    }
}
