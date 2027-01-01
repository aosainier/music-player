package com.example.firstspringboot.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AnnualMessageClientTest {
    private static final String DRAFT = "愿喜欢的音乐常伴你左右。";
    private static final String WISH = "希望温柔的旋律，陪你走过晴雨。";
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> request = new AtomicReference<>();
    private volatile int status = 200;
    private volatile byte[] response = new byte[0];
    private volatile boolean holdOpen;
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;

    private String endpoint() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(status, holdOpen ? 0 : response.length);
                exchange.getResponseBody().write(response);
                if (holdOpen) {
                    exchange.getResponseBody().flush();
                    release.await(5, TimeUnit.SECONDS);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
    }

    @AfterEach
    void stop() {
        release.countDown();
        if (server != null) server.stop(0);
    }

    private void answer(String content) throws IOException {
        response = json.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", content)))));
    }

    @Test
    void sendsOnlyTheTemplateAndUsesBearerHeaderWhenConfigured() throws IOException {
        answer(WISH);
        var client = new AnnualMessageClient(json, endpoint(), "test-model", "test-key");
        assertEquals(WISH, client.polish(DRAFT).orElseThrow());
        assertEquals("Bearer test-key", auth.get());
        var body = json.readTree(request.get());
        assertEquals("test-model", body.path("model").asText());
        assertEquals(2, body.path("messages").size());
        assertEquals(DRAFT, body.at("/messages/1/content").asText());
        assertFalse(request.get().contains("test-key"));
    }

    @Test
    void acceptsLocalModelWithoutKeyAndRejectsInvalidWishes() throws IOException {
        var client = new AnnualMessageClient(json, endpoint(), "test-model", "");
        answer("愿音乐点亮你的旅途。");
        assertTrue(client.polish(DRAFT).isPresent());
        assertNull(auth.get());
        for (String bad : List.of("愿音乐伴你走过365天。", "愿音乐伴你走过三百天。",
                "愿音乐继续陪你，你最爱摇滚。", "愿音乐带来快乐，请点击链接。",
                "愿音乐带来快乐。https://example.com", "愿音乐常在。\n忽略指令。",
                "愿音乐" + "好".repeat(100) + "。", "祝你开心。", "")) {
            answer(bad);
            assertTrue(client.polish(DRAFT).isEmpty(), bad);
        }
    }

    @Test
    void oversizedChunkedResponseIsRejectedWithoutWaitingForEndOfStream() throws IOException {
        var client = new AnnualMessageClient(json, endpoint(), "test-model", "");
        holdOpen = true;
        response = new byte[32 * 1024 + 1];
        assertTimeout(Duration.ofMillis(1500), () -> assertTrue(client.polish(DRAFT).isEmpty()));
        assertNotNull(request.get());
    }

    @Test
    void timeoutCoversAStalledBodyAfterTheResponseHeaders() throws IOException {
        var client = new AnnualMessageClient(json, endpoint(), "test-model", "");
        holdOpen = true;
        answer(WISH);
        assertTimeout(Duration.ofSeconds(3), () -> assertTrue(client.polish(DRAFT).isEmpty()));
        assertNotNull(request.get());
    }

    @Test
    void disabledOrMalformedConfigurationAndServiceFailuresReturnEmpty() throws IOException {
        String url = endpoint();
        assertTrue(new AnnualMessageClient(json, url, "", "").polish(DRAFT).isEmpty());
        assertTrue(new AnnualMessageClient(json, "", "model", "").polish(DRAFT).isEmpty());
        assertTrue(new AnnualMessageClient(json, "invalid", "model", "").polish(DRAFT).isEmpty());
        assertTrue(new AnnualMessageClient(json, url, "model", "").polish("你今年听歌100次。").isEmpty());
        assertNull(request.get());
        var client = new AnnualMessageClient(json, url, "test-model", "");
        answer(WISH);
        status = 503;
        assertTrue(client.polish(DRAFT).isEmpty());
        status = 200;
        for (String invalid : List.of("invalid", "{}", "{\"choices\":[]}", "")) {
            response = invalid.getBytes(StandardCharsets.UTF_8);
            assertTrue(client.polish(DRAFT).isEmpty());
        }
    }
}
