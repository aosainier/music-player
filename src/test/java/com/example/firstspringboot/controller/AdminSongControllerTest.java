package com.example.firstspringboot.controller;

import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.AdminSongAuditDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.AdminSongUnbanDTO;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AdminSongAuditService;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.vo.AdminBannedSongVO;
import com.example.firstspringboot.vo.AdminPendingSongVO;
import com.example.firstspringboot.vo.AdminSongAuditVO;
import com.example.firstspringboot.vo.AuditLogVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminSongController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminSongControllerTest {

    private static final long ACCOUNT_ID = 1L;
    private static final String TOKEN = "admin-song-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private AdminSongAuditService adminSongAuditService;

    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        mvc.perform(get("/admin/songs/pending"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(post("/admin/songs/5/audit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"remark\":\"ok\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(sessions, users, adminSongAuditService);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CREATOR"})
    void nonAdminRolesAreForbidden(UserRole role) throws Exception {
        authenticateAs(role);

        mvc.perform(get("/admin/songs/pending")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(post("/admin/songs/5/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"remark\":\"ok\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(adminSongAuditService);
    }

    @Test
    void adminCanListPendingSongsAndAudit() throws Exception {
        authenticateAs(UserRole.ADMIN);

        AdminPendingSongVO item = new AdminPendingSongVO(
                5L, "夜航船", "独立歌手", "EP", "民谣",
                "https://cdn/cover.jpg", "https://cdn/preview.mp3", 210,
                SongAuditStatus.PENDING, SongPublishStatus.OFFLINE, null,
                10L, "alice", "Alice", "https://cdn/avatar.jpg", null, null);
        when(adminSongAuditService.listPendingSongs(1, 20))
                .thenReturn(new PageVO<>(1, 20, 1, List.of(item)));
        when(adminSongAuditService.auditSong(5L, new AdminSongAuditDTO(true, "通过")))
                .thenReturn(new AdminSongAuditVO(5L, "夜航船", SongAuditStatus.APPROVED, SongPublishStatus.ONLINE,
                        SongModerationStatus.NORMAL, "通过", null, null, null, null));

        mvc.perform(get("/admin/songs/pending")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].previewUrl").value("https://cdn/preview.mp3"));

        mvc.perform(post("/admin/songs/5/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"remark\":\"通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auditStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.publishStatus").value("ONLINE"));

        verify(adminSongAuditService).listPendingSongs(1, 20);
        verify(adminSongAuditService).auditSong(5L, new AdminSongAuditDTO(true, "通过"));
    }

    @Test
    void adminCanBanUnbanListBannedAndViewAuditLogs() throws Exception {
        authenticateAs(UserRole.ADMIN);

        AdminSongAuditVO bannedVo = new AdminSongAuditVO(5L, "夜航船", SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE,
                SongModerationStatus.BANNED, null, "侵权", null, ACCOUNT_ID, null);
        AdminSongAuditVO unbannedVo = new AdminSongAuditVO(5L, "夜航船", SongAuditStatus.PENDING, SongPublishStatus.OFFLINE,
                SongModerationStatus.NORMAL, "复核解封", null, null, null, null);
        AdminBannedSongVO bannedItem = new AdminBannedSongVO(5L, "夜航船", "独立歌手", "EP", null, 10L, "alice", "Alice",
                SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE, SongModerationStatus.BANNED, "侵权", null, ACCOUNT_ID);
        AuditLogVO logVo = new AuditLogVO(1L, ACCOUNT_ID, "ADMIN", AuditTargetType.SONG, 5L,
                "SONG_BAN", "audit=APPROVED,publish=ONLINE,moderation=NORMAL",
                "audit=APPROVED,publish=OFFLINE,moderation=BANNED", "侵权", null);

        when(adminSongAuditService.banSong(5L, new AdminSongBanDTO("侵权"))).thenReturn(bannedVo);
        when(adminSongAuditService.unbanSong(5L, new AdminSongUnbanDTO("复核解封"))).thenReturn(unbannedVo);
        when(adminSongAuditService.listBannedSongs(1, 20)).thenReturn(new PageVO<>(1, 20, 1, List.of(bannedItem)));
        when(adminSongAuditService.listSongAuditLogs(5L, 50)).thenReturn(List.of(logVo));

        mvc.perform(post("/admin/songs/5/ban")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"侵权\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("BANNED"));

        mvc.perform(post("/admin/songs/5/unban")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"复核解封\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("NORMAL"))
                .andExpect(jsonPath("$.data.auditStatus").value("PENDING"));

        mvc.perform(get("/admin/songs/banned")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(get("/admin/songs/5/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].action").value("SONG_BAN"));
    }

    @Test
    void missingApprovedFlagReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.ADMIN);

        mvc.perform(post("/admin/songs/5/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"缺少布尔值\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(adminSongAuditService);
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }
}
