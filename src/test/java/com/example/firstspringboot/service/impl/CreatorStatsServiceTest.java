package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.dto.DailyPlayStatDTO;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayDailyStatsMapper;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.SongDailyTrendPointVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatorStatsServiceTest {

    private static final Long CREATOR_ID = 42L;
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-20T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDate YESTERDAY = LocalDate.of(2026, 12, 19);

    @Mock
    private SongMapper songMapper;
    @Mock
    private SongPlayDailyStatsMapper dailyStatsMapper;
    @Mock
    private SongLikeMapper songLikeMapper;

    @InjectMocks
    private CreatorSongServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "clock", FIXED_CLOCK);
        authenticate(CREATOR_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void overviewReturnsZerosWhenCreatorHasNoSongs() {
        when(songMapper.selectCount(any())).thenReturn(0L);

        CreatorStatsOverviewVO overview = service.overview();

        assertEquals(new CreatorStatsOverviewVO(0L, 0L, 0L, 0L), overview);
        verifyNoInteractions(dailyStatsMapper, songLikeMapper);
    }

    @Test
    void overviewAggregatesCreatorSongsPlaysLikesAndYesterdayPlays() {
        when(songMapper.selectCount(any())).thenReturn(3L);
        when(dailyStatsMapper.sumEffectivePlaysByCreator(CREATOR_ID)).thenReturn(1280L);
        when(songLikeMapper.countByCreatorId(CREATOR_ID)).thenReturn(64L);
        when(dailyStatsMapper.sumEffectivePlaysByCreatorOnDate(CREATOR_ID, YESTERDAY)).thenReturn(95L);

        CreatorStatsOverviewVO overview = service.overview();

        assertEquals(new CreatorStatsOverviewVO(3L, 1280L, 64L, 95L), overview);
        verify(dailyStatsMapper).sumEffectivePlaysByCreator(CREATOR_ID);
        verify(songLikeMapper).countByCreatorId(CREATOR_ID);
        verify(dailyStatsMapper).sumEffectivePlaysByCreatorOnDate(CREATOR_ID, YESTERDAY);
    }

    @Test
    void songTrendSevenDaysZeroFillsMissingDatesInOrder() {
        Long songId = 7L;
        LocalDate start = LocalDate.of(2026, 12, 13);
        when(songMapper.selectById(songId)).thenReturn(songOf(songId, CREATOR_ID, "夜航船"));
        when(dailyStatsMapper.selectDailyTrendBySong(songId, start, YESTERDAY)).thenReturn(List.of(
                new DailyPlayStatDTO(LocalDate.of(2026, 12, 14), 12L),
                new DailyPlayStatDTO(LocalDate.of(2026, 12, 19), 5L)
        ));
        when(songLikeMapper.countBySongId(songId)).thenReturn(18L);

        SongPlayTrendVO result = service.songTrend(songId, 7);

        assertEquals(songId, result.getSongId());
        assertEquals("夜航船", result.getSongName());
        assertEquals(7, result.getDays());
        assertEquals(18L, result.getLikeCount());
        assertEquals(List.of(
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 13), 0L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 14), 12L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 15), 0L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 16), 0L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 17), 0L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 18), 0L),
                new SongDailyTrendPointVO(LocalDate.of(2026, 12, 19), 5L)
        ), result.getTrend());
    }

    @Test
    void songTrendThirtyDaysReturnsThirtyZeroFilledPoints() {
        Long songId = 8L;
        LocalDate start = LocalDate.of(2026, 11, 20);
        when(songMapper.selectById(songId)).thenReturn(songOf(songId, CREATOR_ID, "晨风"));
        when(dailyStatsMapper.selectDailyTrendBySong(songId, start, YESTERDAY)).thenReturn(List.of());
        when(songLikeMapper.countBySongId(songId)).thenReturn(3L);

        SongPlayTrendVO result = service.songTrend(songId, 30);

        assertEquals(30, result.getDays());
        assertEquals(30, result.getTrend().size());
        assertEquals(LocalDate.of(2026, 11, 20), result.getTrend().get(0).getDate());
        assertEquals(YESTERDAY, result.getTrend().get(29).getDate());
        assertEquals(3L, result.getLikeCount());
        verify(dailyStatsMapper).selectDailyTrendBySong(songId, start, YESTERDAY);
    }

    @Test
    void songTrendRejectsNonOwnerWithAccessDenied() {
        Long songId = 9L;
        when(songMapper.selectById(songId)).thenReturn(songOf(songId, 99L, "他人的歌"));

        assertThrows(AccessDeniedException.class, () -> service.songTrend(songId, 7));
        verifyNoInteractions(dailyStatsMapper, songLikeMapper);
    }

    @Test
    void songTrendRejectsMissingSongWithBusinessException() {
        when(songMapper.selectById(10L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.songTrend(10L, 7));
        verifyNoInteractions(dailyStatsMapper, songLikeMapper);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 14, -7})
    void songTrendRejectsInvalidDays(int invalidDays) {
        assertThrows(IllegalArgumentException.class, () -> service.songTrend(7L, invalidDays));
        verifyNoInteractions(songMapper, dailyStatsMapper, songLikeMapper);
    }

    @Test
    void songTrendRejectsInvalidSongId() {
        assertThrows(IllegalArgumentException.class, () -> service.songTrend(0L, 7));
        verifyNoInteractions(songMapper, dailyStatsMapper, songLikeMapper);
    }

    private static void authenticate(Long userId) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("ROLE_CREATOR")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private static Song songOf(Long id, Long creatorId, String name) {
        Song song = new Song();
        song.setId(id);
        song.setCreatorId(creatorId);
        song.setName(name);
        return song;
    }
}
