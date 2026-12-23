package com.example.firstspringboot.room;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.vo.SongVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class RoomServiceTest {
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final SongMapper songs = mock(SongMapper.class);
    private final Clock clock = mock(Clock.class);
    private final Map<String, String> storage = new HashMap<>();
    private final AtomicBoolean race = new AtomicBoolean();
    private final RoomService rooms = new RoomService(redis, new ObjectMapper(), songs, clock);
    private long now = 1_000_000;
    private String room;

    @BeforeEach
    void setup() {
        when(clock.millis()).thenAnswer(call -> now);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> storage.get(call.getArgument(0)));
        when(values.setIfAbsent(anyString(), anyString(), eq(Duration.ofHours(6))))
                .thenAnswer(call -> storage.putIfAbsent(call.getArgument(0), call.getArgument(1)) == null);
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), eq("21600000")))
                .thenAnswer(call -> {
                    String key = call.<List<String>>getArgument(1).get(0);
                    if (race.getAndSet(false)) rooms.join(room, 3L);
                    String prior = call.getArgument(2);
                    String next = call.getArgument(3);
                    return storage.replace(key, prior, next) ? 1L : 0L;
                });
        room = rooms.create(1L).code();
    }

    @Test
    void hostControlsPlaybackAndHeartbeatKeepsPositionAnchor() {
        Song song = publicSong(10L);
        when(songs.selectById(10L)).thenReturn(song);
        when(songs.selectBatchIds(List.of(10L))).thenReturn(List.of(song));
        rooms.join(room.toLowerCase(Locale.ROOT), 2L);
        rooms.command(room, 2L, command("ADD", 10L));
        RoomCommand playback = new RoomCommand("PLAYBACK", 10L, true, 12.5, null);
        assertThatThrownBy(() -> rooms.command(room, 2L, playback))
                .isInstanceOf(BusinessException.class).hasMessageContaining("房主");
        RoomSnapshot playing = rooms.command(room, 1L, playback);
        now += 10_000;
        clearInvocations(songs);
        assertThat(rooms.heartbeat(room, 2L, playing.revision())).isNull();
        assertThat(rooms.sweep(room, playing.revision())).isNull();
        verifyNoInteractions(songs);
        RoomSnapshot heartbeat = rooms.snapshot(room, 2L);
        assertThat(heartbeat.revision()).isEqualTo(playing.revision());
        assertThat(heartbeat.updatedAt()).isEqualTo(playing.updatedAt());
        assertThat(heartbeat.position()).isEqualTo(12.5);
        assertThat(heartbeat.playing()).isTrue();
        assertThat(heartbeat.serverTime()).isEqualTo(now);
    }

    @Test
    void expiredHostHandsOverToFirstActiveMember() {
        rooms.join(room, 2L);
        rooms.join(room, 3L);
        now += 10_000;
        rooms.command(room, 2L, command("PING", null));
        rooms.command(room, 3L, command("PING", null));
        now += 20_000;
        RoomSnapshot current = rooms.sweep(room, 3L);
        assertThat(current.hostId()).isEqualTo(2L);
        assertThat(current.members()).extracting(RoomSnapshot.Member::userId).containsExactly(2L, 3L);
        assertThatThrownBy(() -> rooms.snapshot(room, 1L)).isInstanceOf(BusinessException.class);
        RoomSnapshot rejoined = rooms.join(room, 1L);
        assertThat(rejoined.hostId()).isEqualTo(2L);
        assertThat(rejoined.members()).extracting(RoomSnapshot.Member::userId).containsExactly(2L, 3L, 1L);
    }

    @Test
    void compareAndSetRetriesWithoutDroppingConcurrentJoin() {
        race.set(true);
        RoomSnapshot current = rooms.join(room, 2L);
        assertThat(current.members()).extracting(RoomSnapshot.Member::userId).containsExactly(1L, 3L, 2L);
        assertThat(current.revision()).isEqualTo(3L);
    }

    @Test
    void queueKeepsInsertionOrderAndExcludesNonpublicSongsAndRawUrls() {
        Song first = publicSong(11L);
        Song second = publicSong(10L);
        Song hidden = publicSong(12L);
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectById(11L)).thenReturn(first);
        when(songs.selectById(10L)).thenReturn(second);
        when(songs.selectById(12L)).thenReturn(hidden);
        when(songs.selectBatchIds(List.of(11L))).thenReturn(List.of(first));
        when(songs.selectBatchIds(List.of(11L, 10L))).thenReturn(List.of(second, first));
        rooms.command(room, 1L, command("ADD", 11L));
        RoomSnapshot snapshot = rooms.command(room, 1L, command("ADD", 10L));
        assertThat(snapshot.queue()).extracting(SongVO::getId).containsExactly(11L, 10L);
        assertThat(snapshot.queue()).allSatisfy(song -> assertThat(song.getUrl()).isNull());
        assertThatThrownBy(() -> rooms.command(room, 1L, command("ADD", 12L)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不可播放");
    }

    @Test
    void chatRequiresMembershipAndRateLimitsWithTrimmedMessage() {
        RoomCommand message = new RoomCommand("CHAT", null, null, null, "  一起听歌  ");
        assertThatThrownBy(() -> rooms.command(room, 2L, message)).isInstanceOf(BusinessException.class);
        rooms.join(room, 2L);
        RoomSnapshot first = rooms.command(room, 2L, message);
        assertThat(first.messages()).containsExactly(new RoomSnapshot.Message(2L, "一起听歌", now));
        assertThatThrownBy(() -> rooms.command(room, 2L, message))
                .isInstanceOf(BusinessException.class).hasMessageContaining("过快");
    }

    private static RoomCommand command(String type, Long songId) {
        return new RoomCommand(type, songId, null, null, null);
    }

    private static Song publicSong(long id) {
        Song song = new Song();
        song.setId(id);
        song.setName("测试歌曲");
        song.setDuration(120);
        song.setUrl("/internal/audio.mp3");
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        return song;
    }
}
