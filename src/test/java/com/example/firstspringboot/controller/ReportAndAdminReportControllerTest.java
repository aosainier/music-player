package com.example.firstspringboot.controller;

import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.AdminReportHandleDTO;
import com.example.firstspringboot.dto.ContentReportCreateDTO;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.ContentReportService;
import com.example.firstspringboot.vo.AdminReportVO;
import com.example.firstspringboot.vo.ContentReportVO;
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

@WebMvcTest({ReportController.class, AdminReportController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ReportAndAdminReportControllerTest {

    private static final long ACCOUNT_ID = 7L;
    private static final String TOKEN = "report-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private ContentReportService contentReportService;

    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        mvc.perform(post("/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"SONG\",\"targetId\":10,\"reason\":\"bad\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(get("/admin/reports"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(post("/admin/reports/1/handle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"offlineSong\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(sessions, users, contentReportService);
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void anyAuthenticatedUserCanSubmitReport(UserRole role) throws Exception {
        authenticateAs(role);
        ContentReportCreateDTO expected = new ContentReportCreateDTO(ContentReportTargetType.SONG, 10L, "侵权");
        when(contentReportService.submitReport(expected))
                .thenReturn(new ContentReportVO(100L, ContentReportTargetType.SONG, 10L, "侵权", ContentReportStatus.PENDING, null));

        mvc.perform(post("/report")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"SONG\",\"targetId\":10,\"reason\":\"侵权\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(100));

        verify(contentReportService).submitReport(expected);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CREATOR"})
    void nonAdminCannotAccessAdminReports(UserRole role) throws Exception {
        authenticateAs(role);

        mvc.perform(get("/admin/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(post("/admin/reports/1/handle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISMISSED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(contentReportService);
    }

    @Test
    void signedInUserCanListOwnReportsAndGuestCannotReadThem() throws Exception {
        mvc.perform(get("/report/mine")).andExpect(status().isForbidden());
        authenticateAs(UserRole.USER);
        when(contentReportService.listMyReports(2, 10)).thenReturn(new PageVO<>(2, 10, 3, List.of()));
        mvc.perform(get("/report/mine").param("page", "2").param("pageSize", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(2));
    }

    @Test
    void adminCanListAndHandleReports() throws Exception {
        authenticateAs(UserRole.ADMIN);
        AdminReportVO vo = new AdminReportVO(
                1L, 42L, "bob", "Bob",
                ContentReportTargetType.SONG, 10L, "《测试歌》 - 歌手A", SongPublishStatus.OFFLINE,
                SongModerationStatus.BANNED,
                "侵权", ContentReportStatus.RESOLVED,
                ACCOUNT_ID, "admin", "Admin", "下架处理", null, null, "原始证据");
        when(contentReportService.listReports(ContentReportStatus.PENDING, ContentReportTargetType.SONG, 1, 20))
                .thenReturn(new PageVO<>(1, 20, 1, List.of(vo)));
        when(contentReportService.handleReport(1L, new AdminReportHandleDTO(ContentReportStatus.RESOLVED, "下架处理", true)))
                .thenReturn(vo);

        mvc.perform(get("/admin/reports")
                        .param("status", "PENDING")
                        .param("targetType", "SONG")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(post("/admin/reports/1/handle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"remark\":\"下架处理\",\"offlineSong\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                .andExpect(jsonPath("$.data.targetSongPublishStatus").value("OFFLINE"));

        verify(contentReportService).listReports(ContentReportStatus.PENDING, ContentReportTargetType.SONG, 1, 20);
        verify(contentReportService).handleReport(1L, new AdminReportHandleDTO(ContentReportStatus.RESOLVED, "下架处理", true));
    }

    @Test
    void invalidReportPayloadReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(post("/report")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"SONG\",\"targetId\":0,\"reason\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(contentReportService);
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }
}
