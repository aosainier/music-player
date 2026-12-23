package com.example.firstspringboot.room.web;

import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.room.RoomCommand;
import com.example.firstspringboot.room.RoomService;
import com.example.firstspringboot.room.RoomSnapshot;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
@Slf4j
public class RoomSocket extends TextWebSocketHandler {
    private final RoomService rooms;
    private final RoomBroadcast broadcast;
    private final ObjectMapper mapper;
    private final Map<String, Peer> peers = new ConcurrentHashMap<>();

    @PostConstruct
    void initialize() {
        broadcast.subscribe(snapshot -> peers.values().stream()
                .filter(peer -> peer.access.code().equals(snapshot.code()))
                .forEach(peer -> sendSnapshot(peer, snapshot)));
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        RoomTickets.Access access = (RoomTickets.Access) session.getAttributes().get(RoomWebSocketConfig.ACCESS);
        if (access == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        session.setTextMessageSizeLimit(4096);
        Peer peer = new Peer(access, new ConcurrentWebSocketSessionDecorator(session, 5000, 128 * 1024));
        try {
            RoomSnapshot snapshot = rooms.snapshot(access.code(), access.userId());
            peers.put(session.getId(), peer);
            sendSnapshot(peer, snapshot);
            // Catch a change that arrived between the read and registration.
            sendSnapshot(peer, rooms.snapshot(access.code(), access.userId()));
        } catch (RuntimeException error) {
            close(peer, CloseStatus.POLICY_VIOLATION);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Peer peer = peers.get(session.getId());
        if (peer == null) return;
        long now = System.currentTimeMillis();
        if (now - peer.windowStarted >= 1000) {
            peer.windowStarted = now;
            peer.windowMessages = 0;
        }
        if (++peer.windowMessages > 25) {
            close(peer, CloseStatus.POLICY_VIOLATION);
            return;
        }
        peer.lastSeen = now;
        try {
            RoomCommand request = mapper.readValue(message.getPayload(), RoomCommand.class);
            if (request == null) throw new IllegalArgumentException("消息格式无效");
            if ("PING".equals(request.type())) {
                RoomSnapshot updated;
                try {
                    updated = rooms.heartbeat(peer.access.code(), peer.access.userId(), peer.revision);
                } catch (BusinessException error) {
                    close(peer, CloseStatus.POLICY_VIOLATION);
                    return;
                }
                send(peer, Map.of("type", "PONG", "serverTime", System.currentTimeMillis()));
                if (updated != null) broadcast.publish(updated);
                return;
            }
            RoomSnapshot updated = rooms.command(peer.access.code(), peer.access.userId(), request);
            if (updated != null && updated.revision() > peer.revision) broadcast.publish(updated);
            if ("LEAVE".equals(request.type())) close(peer, CloseStatus.NORMAL);
        } catch (BusinessException | IllegalArgumentException error) {
            send(peer, Map.of("error", error.getMessage() == null ? "房间操作失败" : error.getMessage()));
        } catch (JsonProcessingException error) {
            send(peer, Map.of("error", "消息格式无效"));
        } catch (RuntimeException error) {
            log.debug("房间操作失败", error);
            send(peer, Map.of("error", "房间暂时不可用"));
        }
    }

    @Scheduled(fixedDelay = 5000)
    void maintainRooms() {
        long now = System.currentTimeMillis();
        peers.values().stream().filter(peer -> now - peer.lastSeen > 60_000)
                .forEach(peer -> close(peer, CloseStatus.GOING_AWAY));
        Map<String, Long> revisions = new HashMap<>();
        peers.values().forEach(peer -> revisions.merge(peer.access.code(), peer.revision, Math::min));
        revisions.forEach((code, revision) -> {
            try {
                RoomSnapshot snapshot = rooms.sweep(code, revision);
                if (snapshot != null) broadcast.publish(snapshot);
            } catch (RuntimeException error) {
                log.debug("房间维护暂时失败 {}", code, error);
            }
        });
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        peers.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Peer peer = peers.get(session.getId());
        if (peer != null) close(peer, CloseStatus.SERVER_ERROR);
    }

    private void sendSnapshot(Peer peer, RoomSnapshot snapshot) {
        synchronized (peer) {
            if (snapshot.revision() <= peer.revision) return;
            if (snapshot.members().stream().noneMatch(member -> member.userId() == peer.access.userId())) {
                close(peer, CloseStatus.POLICY_VIOLATION);
                return;
            }
            peer.revision = snapshot.revision();
            send(peer, snapshot);
        }
    }

    private void send(Peer peer, Object payload) {
        try {
            peer.socket.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        } catch (IOException | RuntimeException error) {
            close(peer, CloseStatus.SERVER_ERROR);
        }
    }

    private void close(Peer peer, CloseStatus status) {
        peers.remove(peer.socket.getId(), peer);
        try {
            peer.socket.close(status);
        } catch (IOException error) {
            log.debug("关闭房间连接失败", error);
        }
    }

    private static final class Peer {
        private final RoomTickets.Access access;
        private final WebSocketSession socket;
        private volatile long lastSeen = System.currentTimeMillis();
        private long windowStarted;
        private int windowMessages;
        private volatile long revision = -1;

        private Peer(RoomTickets.Access access, WebSocketSession socket) {
            this.access = access;
            this.socket = socket;
        }
    }
}
