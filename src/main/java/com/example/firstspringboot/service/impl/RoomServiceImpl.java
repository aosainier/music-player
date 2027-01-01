package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.RoomBroadcast;
import com.example.firstspringboot.common.RoomTickets;
import com.example.firstspringboot.dto.RoomCommandDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.RoomService;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.vo.RoomSnapshotVO;
import com.example.firstspringboot.vo.SongVO;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

@Service
@NoArgsConstructor
@AllArgsConstructor
public class RoomServiceImpl implements RoomService {
    private static final long MEMBER_TIMEOUT_MS = 30_000;
    private static final Duration ROOM_TTL = Duration.ofHours(6);
    private static final int MAX_MEMBERS = 20;
    private static final int MAX_SONGS = 50;
    private static final int MAX_MESSAGES = 50;
    private static final int MAX_MESSAGE_LENGTH = 300;
    private static final int MAX_CAS_ATTEMPTS = 12;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> SAVE_IF_UNCHANGED = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
            return 1
            """, Long.class);

    @Resource(name = "redisTemplate")
    private RedisTemplate<String, String> redisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private SongMapper songMapper;

    @Resource
    private RoomBroadcast roomBroadcast;

    @Resource
    private RoomTickets roomTickets;

    private Clock clock = Clock.systemUTC();

    @Override
    public RoomSnapshotVO create(long userId) {
        for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
            long now = clock.millis();
            RoomState state = new RoomState();
            state.code = newCode();
            state.hostId = userId;
            state.updatedAt = now;
            state.revision = 1;
            state.members.add(new RoomState.Member(userId, now, 0));
            if (Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key(state.code), encode(state), ROOM_TTL))) {
                return view(state);
            }
        }
        throw new BusinessException("暂时无法创建房间，请重试");
    }

    @Override
    public RoomSnapshotVO join(String code, long userId) {
        RoomSnapshotVO room = change(code, true, (state, now) -> {
            int index = memberIndex(state, userId);
            if (index >= 0) {
                touch(state, index, now);
                return;
            }
            if (state.members.size() >= MAX_MEMBERS) throw new BusinessException("房间人数已满");
            state.members.add(new RoomState.Member(userId, now, 0));
            state.selectHost(now);
            state.revision++;
        });
        roomBroadcast.publish(room);
        return room;
    }

    @Override
    public RoomSnapshotVO snapshot(String code, long userId) {
        return change(code, true, (state, now) -> requireMember(state, userId));
    }

    @Override
    public String issueTicket(String code, long userId) {
        RoomSnapshotVO room = snapshot(code, userId);
        return roomTickets.issue(room.getCode(), userId);
    }

    @Override
    public RoomSnapshotVO sweep(String code, long knownRevision) {
        return change(code, false, knownRevision, (state, now) -> {});
    }

    @Override
    public RoomSnapshotVO heartbeat(String code, long userId, long knownRevision) {
        return change(code, true, knownRevision, (state, now) -> touch(state, requireMember(state, userId), now));
    }

    @Override
    public RoomSnapshotVO command(String code, long userId, RoomCommandDTO command) {
        if (command == null || command.getType() == null) throw new BusinessException("缺少房间操作");
        return change(code, true, (state, now) -> {
            int index = requireMember(state, userId);
            switch (command.getType()) {
                case "PING" -> {}
                case "ADD" -> addSong(state, command.getSongId(), now);
                case "REMOVE" -> removeSong(state, userId, command.getSongId(), now);
                case "PLAYBACK" -> setPlayback(state, userId, command, now);
                case "CHAT" -> chat(state, index, command.getText(), now);
                case "LEAVE" -> {
                    state.members.remove(index);
                    state.selectHost(now);
                    state.revision++;
                    return;
                }
                default -> throw new BusinessException("不支持的房间操作");
            }
            touch(state, index, now);
        });
    }

    private RoomSnapshotVO change(String code, boolean required, BiConsumer<RoomState, Long> operation) {
        return change(code, required, Long.MIN_VALUE, operation);
    }

    private RoomSnapshotVO change(String code, boolean required, long knownRevision,
                                BiConsumer<RoomState, Long> operation) {
        String storageKey = key(normalizeCode(code));
        for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
            String prior = redisTemplate.opsForValue().get(storageKey);
            if (prior == null) {
                if (!required) return null;
                throw new BusinessException("房间不存在或已过期");
            }
            RoomState state = decode(prior);
            long now = clock.millis();
            state.expireMembers(now, MEMBER_TIMEOUT_MS);
            operation.accept(state, now);
            String next = encode(state);
            if (prior.equals(next) || Long.valueOf(1).equals(redisTemplate.execute(SAVE_IF_UNCHANGED,
                    List.of(storageKey), prior, next, Long.toString(ROOM_TTL.toMillis())))) {
                return state.revision > knownRevision ? view(state) : null;
            }
        }
        throw new BusinessException("房间状态更新频繁，请重试");
    }

    private void addSong(RoomState state, Long id, long now) {
        if (state.queue.contains(id)) return;
        if (state.queue.size() >= MAX_SONGS) throw new BusinessException("播放队列已满");
        findPublicSong(id);
        state.queue.add(id);
        if (state.songId == null) state.playback(id, false, 0, now);
        else state.revision++;
    }

    private void removeSong(RoomState state, long userId, Long id, long now) {
        if (id == null || !state.queue.contains(id)) return;
        if (id.equals(state.songId)) {
            requireHost(state, userId);
            state.queue.remove(id);
            state.playback(state.queue.isEmpty() ? null : state.queue.get(0), false, 0, now);
        } else {
            state.queue.remove(id);
            state.revision++;
        }
    }

    private void setPlayback(RoomState state, long userId, RoomCommandDTO command, long now) {
        requireHost(state, userId);
        Song song = findPublicSong(command.getSongId());
        if (!state.queue.contains(song.getId())) throw new BusinessException("请先将歌曲加入队列");
        Double position = command.getPosition();
        if (position == null || !Double.isFinite(position) || position < 0 || position > 86_400
                || command.getPlaying() == null) {
            throw new BusinessException("播放状态无效");
        }
        state.playback(song.getId(), command.getPlaying(), clamp(position, song), now);
    }

    private static void chat(RoomState state, int index, String text, long now) {
        String message = text == null ? "" : text.strip();
        if (message.isEmpty() || message.length() > MAX_MESSAGE_LENGTH) {
            throw new BusinessException("消息须为 1 至 300 字符");
        }
        var member = state.members.get(index);
        if (now - member.lastChat() < 1_000) throw new BusinessException("消息发送过快，请稍后重试");
        state.members.set(index, new RoomState.Member(member.userId(), now, now));
        if (state.messages.size() >= MAX_MESSAGES) state.messages.remove(0);
        state.messages.add(new RoomSnapshotVO.Message(member.userId(), message, now));
        state.revision++;
    }

    private static void requireHost(RoomState state, long userId) {
        if (state.hostId != userId) throw new BusinessException("只有房主可以控制播放");
    }

    private static int requireMember(RoomState state, long userId) {
        int index = memberIndex(state, userId);
        if (index < 0) throw new BusinessException("请先加入房间");
        return index;
    }

    private static int memberIndex(RoomState state, long userId) {
        for (int i = 0; i < state.members.size(); i++) {
            if (state.members.get(i).userId() == userId) return i;
        }
        return -1;
    }

    private static void touch(RoomState state, int index, long now) {
        var member = state.members.get(index);
        if (now > member.lastSeen()) {
            state.members.set(index, new RoomState.Member(member.userId(), now, member.lastChat()));
        }
    }

    private Song findPublicSong(Long songId) {
        Song song = songId != null && songId > 0 ? songMapper.selectById(songId) : null;
        if (!SongVisibilityUtil.isPubliclyVisible(song)) throw new BusinessException("歌曲不存在或不可播放");
        return song;
    }

    private RoomSnapshotVO view(RoomState state) {
        Map<Long, Song> visible = new HashMap<>();
        if (!state.queue.isEmpty()) {
            for (Song song : songMapper.selectBatchIds(state.queue)) {
                if (SongVisibilityUtil.isPubliclyVisible(song)) visible.put(song.getId(), song);
            }
        }
        List<SongVO> queue = state.queue.stream().filter(visible::containsKey).map(visible::get)
                .map(song -> {
                    SongVO result = SongVO.from(song);
                    result.setUrl(null);
                    return result;
                }).toList();
        Song activeSong = visible.get(state.songId);
        return new RoomSnapshotVO(state.code, state.hostId,
                state.members.stream().map(member -> new RoomSnapshotVO.Member(member.userId())).toList(),
                queue, activeSong == null ? null : state.songId, state.playing && activeSong != null,
                activeSong == null ? 0 : clamp(state.position, activeSong), state.updatedAt,
                state.revision, List.copyOf(state.messages), clock.millis());
    }

    private String encode(RoomState state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Unable to encode room", error);
        }
    }

    private RoomState decode(String value) {
        try {
            return objectMapper.readValue(value, RoomState.class);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Unable to decode room", error);
        }
    }

    private static double clamp(double position, Song song) {
        Integer duration = song.getDuration();
        return duration != null && duration > 0 ? Math.min(position, duration) : position;
    }

    private static String normalizeCode(String code) {
        String normalized = code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-HJ-NP-Z2-9]{8}")) throw new BusinessException("邀请码无效");
        return normalized;
    }

    private static String key(String code) {
        return "listen:room:" + code + ":state";
    }

    private static String newCode() {
        StringBuilder builder = new StringBuilder(8);
        for (int i = 0; i < 8; i++) builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return builder.toString();
    }

    @JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
    private static class RoomState {
        String code;
        long hostId;
        long revision;
        Long songId;
        boolean playing;
        double position;
        long updatedAt;
        List<Member> members = new ArrayList<>();
        List<Long> queue = new ArrayList<>();
        List<RoomSnapshotVO.Message> messages = new ArrayList<>();

        record Member(long userId, long lastSeen, long lastChat) {}

        void expireMembers(long now, long timeout) {
            if (members.removeIf(member -> now - member.lastSeen() >= timeout)) {
                revision++;
                selectHost(now);
            }
        }

        void selectHost(long now) {
            if (members.stream().anyMatch(member -> member.userId() == hostId)) return;
            hostId = members.isEmpty() ? 0 : members.get(0).userId();
            if (hostId == 0 && playing) {
                position += Math.max(0, now - updatedAt) / 1000.0;
                playing = false;
                updatedAt = now;
            }
        }

        void playback(Long songId, boolean playing, double position, long now) {
            this.songId = songId;
            this.playing = playing;
            this.position = position;
            this.updatedAt = now;
            revision++;
        }
    }
}
