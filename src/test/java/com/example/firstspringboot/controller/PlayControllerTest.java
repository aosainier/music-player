package com.example.firstspringboot.controller;

import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.SongPlayService;
import com.example.firstspringboot.service.SongService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PlayController.class, SongController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class PlayControllerTest {

    private static final String REPORT_PATH = "/play/report";
    private static final String VALID_BODY = """
            {"eventId":"evt-1","songId":17,"playDuration":30,"songDuration":60}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SongPlayService playService;
    @MockitoBean
    private SongService songService;
    @MockitoBean
    private AuthSessionService authSessionService;
    @MockitoBean
    private AccountRoleCache users;

    @Test
    void progressRequiresLogin() throws Exception {
        mvc.perform(post("/play/progress").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(playService);
    }

    @Test
    void progressUsesAuthenticatedAccountAndDoesNotCallRankingReport() throws Exception {
        when(authSessionService.authenticate("access-token")).thenReturn(42L);
        when(users.resolve(eq(42L), anyBoolean())).thenReturn(UserRole.USER);
        mvc.perform(post("/play/progress")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(playService, org.mockito.Mockito.only())
                .saveProgress(new PlayReportDTO("evt-1", 17L, 30, 60, null), 42L);
    }

    @Test
    void guestsCanReportAndUseTheRequestAddress() throws Exception {
        mvc.perform(post(REPORT_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY)
                        .header("X-Forwarded-For", "198.51.100.1")
                        .with(request -> {
                            request.setRemoteAddr("192.0.2.17");
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(playService).report(new PlayReportDTO("evt-1", 17L, 30, 60, null), null, "192.0.2.17");
    }

    @Test
    void authenticatedReportsUseTheAccountFromTheAccessToken() throws Exception {
        when(authSessionService.authenticate("access-token")).thenReturn(42L);
        when(users.resolve(eq(42L), anyBoolean())).thenReturn(UserRole.USER);

        mvc.perform(post(REPORT_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(playService).report(new PlayReportDTO("evt-1", 17L, 30, 60, null), 42L, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"songId\":17,\"playDuration\":30,\"songDuration\":60}",
            "{\"eventId\":\"evt-1\",\"songId\":0,\"playDuration\":30,\"songDuration\":60}",
            "{\"eventId\":\"evt-1\",\"songId\":17,\"playDuration\":-1,\"songDuration\":60}",
            "{\"eventId\":\"evt-1\",\"songId\":17,\"playDuration\":30,\"songDuration\":0}"
    })
    void invalidInputIsRejectedBeforeReporting(String body) throws Exception {
        mvc.perform(post(REPORT_PATH).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(playService);
    }

    @Test
    void legacyPlaybackPostRemainsSuccessfulWithoutReporting() throws Exception {
        mvc.perform(post("/songs/17/play"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verifyNoInteractions(playService, songService);
    }
}
