package com.example.firstspringboot.config;

import com.example.firstspringboot.common.RoomTickets;
import com.example.firstspringboot.controller.RoomSocket;
import com.example.firstspringboot.dto.RoomAccessDTO;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 一起听歌 WebSocket 装配：注册 /ws/rooms 处理器，握手阶段用一次性入场票据
 * 换取房间访问信息；票据缺失、格式无效或已被消费时拒绝握手并返回 401。
 */
@Configuration
@EnableWebSocket
public class RoomWebSocketConfig implements WebSocketConfigurer {

    @Resource
    private RoomSocket roomSocket;

    @Resource
    private RoomTickets roomTickets;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(roomSocket, "/ws/rooms").addInterceptors(roomHandshakeInterceptor());
    }

    private HandshakeInterceptor roomHandshakeInterceptor() {
        return new HandshakeInterceptor() {
            @Override
            public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                           WebSocketHandler handler, Map<String, Object> attributes) {
                String ticket = UriComponentsBuilder.fromUri(request.getURI()).build()
                        .getQueryParams().getFirst("ticket");
                RoomAccessDTO access = roomTickets.consume(ticket);
                if (access == null) {
                    response.setStatusCode(HttpStatus.UNAUTHORIZED);
                    return false;
                }
                attributes.put(RoomSocket.ACCESS, access);
                return true;
            }

            @Override
            public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler handler, Exception exception) {
            }
        };
    }
}
