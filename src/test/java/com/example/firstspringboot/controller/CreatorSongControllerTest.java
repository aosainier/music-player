package com.example.firstspringboot.controller;

import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.CreatorSongService;
import com.example.firstspringboot.vo.CreatorSongVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CreatorSongController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class CreatorSongControllerTest {

    private static final long ACCOUNT_ID = 42L;
    private static final String TOKEN = "creator-song-token";
    private static final String CREATE_BODY = """
            {
              "name":"夜航船",
              "artist":"独立音乐人",
              "album":"第一张EP",
              "genre":"民谣",
              "duration":210,
              "audioObjectKey":"2026/12/track.mp3",
              "coverUrl":"http://localhost:9000/music-cover/2026/12/cover.jpg"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private CreatorSongService creatorSongService;
    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        mvc.perform(post("/creator/songs").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(get("/creator/songs"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(put("/creator/songs/7/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publishStatus\":\"ONLINE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(sessions, users, creatorSongService);
    }

    @Test
    void regularUserIsBlockedFromAllCreatorSongEndpoints() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(post("/creator/songs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(get("/creator/songs").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(put("/creator/songs/7/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publishStatus\":\"ONLINE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(creatorSongService);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CREATOR", "ADMIN"})
    void creatorAndAdminCanCreateListAndToggleSongs(UserRole role) throws Exception {
        authenticateAs(role);
        CreatorSongCreateDTO expectedCreate = new CreatorSongCreateDTO(
                "夜航船", "独立音乐人", "第一张EP", "民谣", 210,
                "2026/12/track.mp3", "http://localhost:9000/music-cover/2026/12/cover.jpg", null);
        CreatorSongVO pendingVo = sampleVo(7L, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE, "pending");
        CreatorSongVO onlineVo = sampleVo(7L, SongAuditStatus.APPROVED, SongPublishStatus.ONLINE, "ready");

        when(creatorSongService.createSong(expectedCreate)).thenReturn(pendingVo);
        when(creatorSongService.listMySongs(1, 20))
                .thenReturn(new PageVO<>(1, 20, 1, List.of(pendingVo)));
        when(creatorSongService.updatePublishStatus(7L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE)))
                .thenReturn(onlineVo);

        mvc.perform(post("/creator/songs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auditStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.publishStatus").value("OFFLINE"))
                .andExpect(jsonPath("$.data.lyricJobStatus").value("pending"));

        mvc.perform(get("/creator/songs").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].lyricJobStatus").value("pending"));

        mvc.perform(put("/creator/songs/7/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publishStatus\":\"ONLINE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishStatus").value("ONLINE"));

        verify(creatorSongService).createSong(expectedCreate);
        verify(creatorSongService).listMySongs(1, 20);
        verify(creatorSongService).updatePublishStatus(7L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE));
    }

    @Test
    void creatorCanResubmitRejectedSong() throws Exception {
        authenticateAs(UserRole.CREATOR);
        CreatorSongResubmitDTO req = new CreatorSongResubmitDTO("新版歌名", null, null, null, null, null, null);
        CreatorSongVO pending = sampleVo(7L, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE, "pending");
        when(creatorSongService.resubmitSong(7L, req)).thenReturn(pending);

        mvc.perform(put("/creator/songs/7/resubmit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"新版歌名\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auditStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.publishStatus").value("OFFLINE"));
    }

    @Test
    void nonOwnerStatusChangeReturnsJsonForbidden() throws Exception {
        authenticateAs(UserRole.CREATOR);
        when(creatorSongService.updatePublishStatus(9L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE)))
                .thenThrow(new AccessDeniedException("无权操作他人的作品"));

        mvc.perform(put("/creator/songs/9/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publishStatus\":\"ONLINE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void invalidCreatePayloadReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.CREATOR);

        mvc.perform(post("/creator/songs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","duration":0,"audioObjectKey":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(creatorSongService);
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }

    private static CreatorSongVO sampleVo(Long id, SongAuditStatus audit, SongPublishStatus publish, String jobStatus) {
        return new CreatorSongVO(id, "夜航船", "独立音乐人", "第一张EP", "民谣",
                "http://localhost:9000/music-cover/2026/12/cover.jpg",
                "minio://music-audio/2026/12/track.mp3", 210, 0L, 0L,
                audit, publish, SongModerationStatus.NORMAL, null, null, null, jobStatus, null, null);
    }
}
