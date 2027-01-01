package com.example.firstspringboot.controller;

import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.SongService;
import com.example.firstspringboot.vo.SongPlayUrlVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SongController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SongPlayUrlControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private SongService songService;

    @Test
    void anonymousUserCanFetchPublicSongPlayUrl() throws Exception {
        Instant expiresAt = Instant.parse("2026-12-20T10:15:00Z");
        when(songService.getPlayUrl(12L)).thenReturn(new SongPlayUrlVO(
                12L,
                "https://cdn.example.com/music-audio/12.mp3?X-Amz-Signature=xyz",
                expiresAt,
                900,
                true
        ));

        mvc.perform(get("/songs/12/play-url"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.songId").value(12))
                .andExpect(jsonPath("$.data.url").value("https://cdn.example.com/music-audio/12.mp3?X-Amz-Signature=xyz"))
                .andExpect(jsonPath("$.data.expiresAt").value("2026-12-20T10:15:00Z"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.data.temporary").value(true));

        verify(songService).getPlayUrl(12L);
    }
}
