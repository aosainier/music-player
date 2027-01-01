package com.example.firstspringboot.controller;

import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.SongRankService;
import com.example.firstspringboot.vo.SongRankVO;
import com.example.firstspringboot.vo.SongVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SongRankController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SongRankControllerTest {
    private static final String PATH = "/rank/list";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SongRankService ranks;
    @MockitoBean
    private AuthSessionService authSessionService;
    @MockitoBean
    private AccountRoleCache users;

    @Test
    void legacyRankingStillReturnsSongsByTotalPlays() throws Exception {
        SongVO song = new SongVO();
        song.setId(17L);
        when(ranks.ranking()).thenReturn(List.of(song));

        mvc.perform(get("/songs/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(17));
        verify(ranks).ranking();
    }

    @Test
    void guestRequestUsesDefaultDayAndLimitAndSerializesEmptyList() throws Exception {
        when(ranks.list(SongRankType.DAY, 20)).thenReturn(List.of());

        mvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));

        verify(ranks).list(SongRankType.DAY, 20);
    }

    @Test
    void returnsPeriodHeatAlongsideFlatSongData() throws Exception {
        SongVO song = new SongVO();
        song.setId(17L);
        song.setName("Example song");
        song.setPlayCount(380L);
        when(ranks.list(SongRankType.WEEK, 7)).thenReturn(List.of(new SongRankVO(song, 15d)));

        mvc.perform(get(PATH).param("type", "WeEk").param("limit", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(17))
                .andExpect(jsonPath("$.data[0].name").value("Example song"))
                .andExpect(jsonPath("$.data[0].playCount").value(380))
                .andExpect(jsonPath("$.data[0].heat").value(15d));
    }

    @ParameterizedTest
    @CsvSource({"unknown,20", "day,0", "day,101", "day,not-a-number"})
    void invalidTypeOrLimitDoesNotQueryRankService(String type, String limit) throws Exception {
        mvc.perform(get(PATH).param("type", type).param("limit", limit))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(ranks);
    }
}
