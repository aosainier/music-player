package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.SongPlayRecorded;
import com.example.firstspringboot.common.TimeConstants;
import com.example.firstspringboot.dto.SongPlayHourDTO;
import com.example.firstspringboot.dto.ListeningHourDTO;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.service.SongPlayService;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongPlayEvent;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.mapper.SongPlaySessionMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongPlayServiceTest {

    private static final String EVENT_ID = "event-1";
    private static final long SONG_ID = 17L;
    private static final long USER_ID = 42L;
    private static final String CLIENT_IP = "192.0.2.10";
    private static final String USER_KEY = "play:dedup:42:17";
    private static final String GUEST_KEY = "play:dedup:192.0.2.10:17";
    private static final Duration WINDOW = Duration.ofMinutes(5);

    @Mock
    private SongMapper songs;
    @Mock
    private SongPlayEventMapper events;
    @Mock
    private SongPlaySessionMapper sessions;
    @Mock
    private RedisTemplate<String, String> redis;
    @Mock
    private ValueOperations<String, String> values;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final SimpleTransactionStatus transaction = new SimpleTransactionStatus();

    @Test
    void storesCumulativeHoursAndIgnoresLateSmallerSnapshots() {
        Song song = new Song();
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        when(songs.selectById(SONG_ID)).thenReturn(song);
        long hour = Instant.now().truncatedTo(ChronoUnit.HOURS).minusSeconds(7200).toEpochMilli();
        var first = new ListeningHourDTO(hour, 12, hour + 3599999);
        var second = new ListeningHourDTO(hour + 3600000, 18, hour + 3618000);
        when(sessions.currentDuration(USER_ID, EVENT_ID, SONG_ID)).thenReturn(30);
        service().saveProgress(new PlayReportDTO(EVENT_ID, SONG_ID, 30, 120, List.of(first, second)), USER_ID);
        service().saveProgress(new PlayReportDTO(EVENT_ID, SONG_ID, 12, 120, List.of(first)), USER_ID);
        verify(sessions).saveHours(eq(USER_ID), eq(EVENT_ID), eq(SONG_ID),
                org.mockito.ArgumentMatchers.argThat(hours -> hours.size() == 2
                        && hours.get(0).getSeconds() == 12 && hours.get(1).getSeconds() == 18));
        assertThatThrownBy(() -> service().saveProgress(
                new PlayReportDTO(EVENT_ID, SONG_ID, 30, 120, List.of(first)), USER_ID))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(events, redis, eventPublisher);
    }

    @ParameterizedTest
    @CsvSource({"12, 240", "240, 240", "260, 240"})
    void savesPersonalTimeIndependentlyOfRanking(int seconds, int duration) {
        Song song = new Song();
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        when(songs.selectById(SONG_ID)).thenReturn(song);

        service().saveProgress(report(seconds, duration), USER_ID);

        verify(sessions).saveProgress(eq(USER_ID), eq(EVENT_ID), eq(SONG_ID), eq(seconds), any());
        verifyNoInteractions(events, redis, transactionManager, eventPublisher);
    }

    @Test
    void acceptsPreviouslySavedHoursAfterALongPauseButRejectsBackdating() {
        Song song = new Song();
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        when(songs.selectById(SONG_ID)).thenReturn(song);
        Instant recent = Instant.now().truncatedTo(ChronoUnit.HOURS).minusSeconds(3600);
        Instant old = recent.minus(9, ChronoUnit.DAYS);
        var start = java.time.LocalDateTime.ofInstant(old, TimeConstants.ZONE);
        var prior = new SongPlayHourDTO(start, 10, start.plusSeconds(10));
        var parts = List.of(new ListeningHourDTO(old.toEpochMilli(), 10, old.plusSeconds(10).toEpochMilli()),
                new ListeningHourDTO(recent.toEpochMilli(), 30, recent.plusSeconds(30).toEpochMilli()));
        var progress = new PlayReportDTO(EVENT_ID, SONG_ID, 40, 120, parts);
        when(sessions.currentDuration(USER_ID, EVENT_ID, SONG_ID)).thenReturn(40);
        when(sessions.hours(USER_ID, EVENT_ID)).thenReturn(List.of(prior)).thenReturn(List.of());
        service().saveProgress(progress, USER_ID);
        verify(sessions).saveHours(eq(USER_ID), eq(EVENT_ID), eq(SONG_ID), any());
        assertThatThrownBy(() -> service().saveProgress(progress, USER_ID))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidProgressAndMissingSongs() {
        assertThatThrownBy(() -> service().saveProgress(report(0, 240), USER_ID))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service().saveProgress(report(86401, 240), USER_ID))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service().saveProgress(report(12, 240), USER_ID))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(sessions);
    }

    @ParameterizedTest
    @CsvSource({
            "29, 60", "29, 120", "29, 59", "14, 30", "0, 1"
    })
    void ignoresPlayBelowThreshold(int played, int duration) {
        service().report(report(played, duration), USER_ID, CLIENT_IP);

        verifyNoInteractions(songs, events, redis, transactionManager, eventPublisher);
    }

    @ParameterizedTest
    @CsvSource({
            "30, 60", "30, 120", "30, 59", "15, 30", "1, 1"
    })
    void countsAtThreshold(int played, int duration) {
        givenSongDuration(null);
        givenRedisResult(USER_KEY, true);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenReturn(1);
        when(songs.update(isNull(), any())).thenReturn(1);

        service().report(report(played, duration), USER_ID, CLIENT_IP);

        ArgumentCaptor<SongPlayEvent> eventCaptor = ArgumentCaptor.forClass(SongPlayEvent.class);
        ArgumentCaptor<SongPlayRecorded> rankEventCaptor = ArgumentCaptor.forClass(SongPlayRecorded.class);
        InOrder writes = inOrder(events, songs, eventPublisher, transactionManager);
        writes.verify(events).insert(eventCaptor.capture());
        writes.verify(songs).update(isNull(), any());
        writes.verify(eventPublisher).publishEvent(rankEventCaptor.capture());
        writes.verify(transactionManager).commit(transaction);
        SongPlayEvent event = eventCaptor.getValue();
        assertThat(event.getEventId()).isEqualTo(EVENT_ID);
        assertThat(event.getSongId()).isEqualTo(SONG_ID);
        assertThat(event.getUserId()).isEqualTo(USER_ID);
        assertThat(event.getPlayDuration()).isEqualTo(played);
        assertThat(rankEventCaptor.getValue().songId()).isEqualTo(SONG_ID);
        assertThat(event.getCreatedAt().getNano()).isZero();
        assertThat(rankEventCaptor.getValue().day()).isEqualTo(event.getCreatedAt().toLocalDate());
    }

    @Test
    void thresholdUsesTheReportedSongDuration() {
        givenSongDuration(120);
        givenRedisResult(USER_KEY, true);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenReturn(1);
        when(songs.update(isNull(), any())).thenReturn(1);

        service().report(report(15, 30), USER_ID, CLIENT_IP);

        verify(events).insert(any(SongPlayEvent.class));
        verify(songs).update(isNull(), any());
    }

    @Test
    void guestUsesIpForWindowAndWritesEventWithoutUserId() {
        givenSongDuration(60);
        givenRedisResult(GUEST_KEY, true);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenReturn(1);
        when(songs.update(isNull(), any())).thenReturn(1);

        service().report(report(30, 60), null, CLIENT_IP);

        verify(values).setIfAbsent(eq(GUEST_KEY), anyString(), eq(WINDOW));
        ArgumentCaptor<SongPlayEvent> eventCaptor = ArgumentCaptor.forClass(SongPlayEvent.class);
        verify(events).insert(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getUserId()).isNull();
    }

    @Test
    void ignoresDifferentEventInSameFiveMinuteWindow() {
        givenSongDuration(60);
        givenRedisResult(USER_KEY, true, false);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenReturn(1);
        when(songs.update(isNull(), any())).thenReturn(1);

        service().report(report(30, 60), USER_ID, CLIENT_IP);
        service().report(new PlayReportDTO("event-2", SONG_ID, 30, 60, null), USER_ID, CLIENT_IP);

        verify(values, times(2)).setIfAbsent(eq(USER_KEY), anyString(), eq(WINDOW));
        verify(events).insert(any(SongPlayEvent.class));
        verify(songs).update(isNull(), any());
        verify(transactionManager).commit(transaction);
        verify(eventPublisher).publishEvent(any(SongPlayRecorded.class));
    }

    @Test
    void redisFailureDoesNotBypassTheRateLimit() {
        givenSongDuration(60);
        when(redis.opsForValue()).thenReturn(values);
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("Redis unavailable");
        when(values.setIfAbsent(eq(USER_KEY), anyString(), eq(WINDOW))).thenThrow(failure);

        assertThatThrownBy(() -> service().report(report(30, 60), USER_ID, CLIENT_IP)).isSameAs(failure);

        verifyNoInteractions(transactionManager, eventPublisher);
        verify(events, never()).insert(any(SongPlayEvent.class));
        verify(songs, never()).update(isNull(), any());
    }

    @Test
    void existingEventDoesNotClaimRedisWindow() {
        when(events.exists(any())).thenReturn(true);

        service().report(report(30, 60), USER_ID, CLIENT_IP);

        verifyNoInteractions(songs, redis, transactionManager, eventPublisher);
        verify(events, never()).insert(any(SongPlayEvent.class));
    }

    @Test
    void duplicateInsertDoesNotIncrementAndReleasesItsWindow() {
        givenSongDuration(60);
        givenRedisResult(USER_KEY, true);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenThrow(new DuplicateKeyException("event exists"));

        service().report(report(30, 60), USER_ID, CLIENT_IP);

        verify(songs, never()).update(isNull(), any());
        verifyNoInteractions(eventPublisher);
        verifyWindowRelease();
    }

    @Test
    void countFailurePropagatesAndReleasesItsWindow() {
        givenSongDuration(60);
        givenRedisResult(USER_KEY, true);
        givenTransaction();
        when(events.insert(any(SongPlayEvent.class))).thenReturn(1);
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        when(songs.update(isNull(), any())).thenThrow(failure);

        assertThatThrownBy(() -> service().report(report(30, 60), USER_ID, CLIENT_IP)).isSameAs(failure);

        verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
        verifyNoInteractions(eventPublisher);
        verifyWindowRelease();
    }

    @Test
    void unknownSongDoesNotReserveWindowOrWriteEvent() {
        assertThatThrownBy(() -> service().report(report(30, 60), USER_ID, CLIENT_IP))
                .isInstanceOf(BusinessException.class);

        verify(events).exists(any());
        verify(events, never()).insert(any(SongPlayEvent.class));
        verifyNoInteractions(redis, transactionManager, eventPublisher);
        verify(songs, never()).update(isNull(), any());
    }

    private void givenSongDuration(Integer duration) {
        Song song = new Song();
        song.setId(SONG_ID);
        song.setDuration(duration);
        when(songs.selectById(SONG_ID)).thenReturn(song);
    }

    private void givenRedisResult(String key, boolean first, Boolean... rest) {
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(eq(key), anyString(), eq(WINDOW))).thenReturn(first, rest);
    }

    private void givenTransaction() {
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
    }

    private void verifyWindowRelease() {
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(values).setIfAbsent(eq(USER_KEY), token.capture(), eq(WINDOW));
        assertThat(token.getValue()).isNotBlank();
        verify(redis).execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
                eq(List.of(USER_KEY)), eq(token.getValue()));
        verify(redis, never()).delete(USER_KEY);
    }

    private SongPlayService service() {
        return new SongPlayServiceImpl(songs, events, redis, new TransactionTemplate(transactionManager), eventPublisher, sessions);
    }

    private static PlayReportDTO report(int played, int duration) {
        return new PlayReportDTO(EVENT_ID, SONG_ID, played, duration, null);
    }
}
