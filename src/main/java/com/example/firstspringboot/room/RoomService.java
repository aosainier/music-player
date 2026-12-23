package com.example.firstspringboot.room;

import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.vo.SongVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

@Service
public class RoomService {
    static final long MEMBER_TIMEOUT_MS = 30_000;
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

    private final RedisTemplate<String, String> redis;
    private final ObjectMapper json;
    private final SongMapper songs;
    private final Clock clock;

    @Autowired
    public RoomService(@Qualifier("redisTemplate") RedisTemplate<String, String> redis,
                       ObjectMapper json, SongMapper songs) {
        this(redis, json, songs, Clock.systemUTC());
    }

    RoomService(RedisTemplate<String, String> redis, ObjectMapper json, SongMapper songs, Clock clock) {
        this.redis = redis;
        this.json = json;
        this.songs = songs;
        this.clock = clock;
    }

    public RoomSnapshot create(long userId) {
        for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
            long now = clock.millis();
            RoomState state = new RoomState();
            state.code = newCode();
            state.hostId = userId;
            state.updatedAt = now;
            state.revision = 1;
            state.members.add(new RoomState.Member(userId, now, 0));
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(state.code), encode(state), ROOM_TTL))) {
                return view(state);
            }
        }
        throw new BusinessException("暂时无法创建房间，请重试");
    }

    public RoomSnapshot join(String code, long userId) {
        return change(code, true, (state, now) -> {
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
    }

    public RoomSnapshot snapshot(String code, long userId) {
        return change(code, true, (state, now) -> requireMember(state, userId));
    }

    /** Returns the room view when the caller has not yet seen the current revision. */
    public RoomSnapshot sweep(String code, long knownRevision) {
        return change(code, false, knownRevision, (state, now) -> {});
    }

    public RoomSnapshot heartbeat(String code, long userId, long knownRevision) {
        return change(code, true, knownRevision, (state, now) -> touch(state, requireMember(state, userId), now));
    }

    public RoomSnapshot command(String code, long userId, RoomCommand command) {
        if (command == null || command.type() == null) throw new BusinessException("缺少房间操作");
        return change(code, true, (state, now) -> {
            int index = requireMember(state, userId);
            switch (command.type()) {
                case "PING" -> {}
                case "ADD" -> addSong(state, command.songId(), now);
                case "REMOVE" -> removeSong(state, userId, command.songId(), now);
                case "PLAYBACK" -> setPlayback(state, userId, command, now);
                case "CHAT" -> chat(state, index, command.text(), now);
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

    private RoomSnapshot change(String code, boolean required, BiConsumer<RoomState, Long> operation) {
        return change(code, required, Long.MIN_VALUE, operation);
    }

    private RoomSnapshot change(String code, boolean required, long knownRevision,
                                BiConsumer<RoomState, Long> operation) {
        String storageKey = key(normalizeCode(code));
        for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
            String prior = redis.opsForValue().get(storageKey);
            if (prior == null) {
                if (!required) return null;
                throw new BusinessException("房间不存在或已过期");
            }
            RoomState state = decode(prior);
            long now = clock.millis();
            state.expireMembers(now, MEMBER_TIMEOUT_MS);
            operation.accept(state, now);
            String next = encode(state);
            if (prior.equals(next) || Long.valueOf(1).equals(redis.execute(SAVE_IF_UNCHANGED,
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

    private void setPlayback(RoomState state, long userId, RoomCommand command, long now) {
        requireHost(state, userId);
        Song song = findPublicSong(command.songId());
        if (!state.queue.contains(song.getId())) throw new BusinessException("请先将歌曲加入队列");
        Double position = command.position();
        if (position == null || !Double.isFinite(position) || position < 0 || position > 86_400
                || command.playing() == null) {
            throw new BusinessException("播放状态无效");
        }
        state.playback(song.getId(), command.playing(), clamp(position, song), now);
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
        state.messages.add(new RoomSnapshot.Message(member.userId(), message, now));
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
        Song song = songId != null && songId > 0 ? songs.selectById(songId) : null;
        if (!SongVisibility.isPubliclyVisible(song)) throw new BusinessException("歌曲不存在或不可播放");
        return song;
    }

    private RoomSnapshot view(RoomState state) {
        Map<Long, Song> visible = new HashMap<>();
        if (!state.queue.isEmpty()) {
            for (Song song : songs.selectBatchIds(state.queue)) {
                if (SongVisibility.isPubliclyVisible(song)) visible.put(song.getId(), song);
            }
        }
        List<SongVO> queue = state.queue.stream().filter(visible::containsKey).map(visible::get)
                .map(song -> {
                    SongVO result = SongVO.from(song);
                    result.setUrl(null);
                    return result;
                }).toList();
        Song activeSong = visible.get(state.songId);
        return new RoomSnapshot(state.code, state.hostId,
                state.members.stream().map(member -> new RoomSnapshot.Member(member.userId())).toList(),
                queue, activeSong == null ? null : state.songId, state.playing && activeSong != null,
                activeSong == null ? 0 : clamp(state.position, activeSong), state.updatedAt,
                state.revision, List.copyOf(state.messages), clock.millis());
    }

    private String encode(RoomState state) {
        try {
            return json.writeValueAsString(state);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Unable to encode room", error);
        }
    }

    private RoomState decode(String value) {
        try {
            return json.readValue(value, RoomState.class);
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
}
