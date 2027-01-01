package com.example.firstspringboot.controller;

import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.exception.CaptchaRequiredException;
import com.example.firstspringboot.exception.GlobalExceptionHandler;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.EmailBindService;
import com.example.firstspringboot.service.PasswordResetService;
import com.example.firstspringboot.service.PhoneAuthService;
import com.example.firstspringboot.service.PlaylistService;
import com.example.firstspringboot.service.SongRecommendationService;
import com.example.firstspringboot.service.UserService;
import com.example.firstspringboot.vo.RefreshTokenVO;
import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.ThemeSearchVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthAndThemeRoutesTest {

    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private UserService users;
    @Mock
    private CaptchaService captchas;
    @Mock
    private PhoneAuthService phoneAuthService;
    @Mock
    private PasswordResetService passwordResetService;
    @Mock
    private EmailBindService emailBindService;
    @Mock
    private SongRecommendationService songRecommendationService;
    @Mock
    private PlaylistService playlistService;

    @InjectMocks
    private AuthController authController;
    @InjectMocks
    private UserController userController;
    @InjectMocks
    private SongRecommendationController songRecommendationController;
    @InjectMocks
    private PlaylistController playlistController;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(authController, userController,
                songRecommendationController, playlistController).build();
    }

    @Test
    void registrationLoginAndLogoutKeepUserPaths() throws Exception {
        String credentials = """
                {"username":"listener","password":"sample123"}
                """;
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk());
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk());
        mvc.perform(post("/user/logout")).andExpect(status().isOk());

        verify(users).register(argThat(dto -> "listener".equals(dto.getUsername())));
        verify(users).login(argThat(dto -> "listener".equals(dto.getUsername())));
        verify(users).logout();
    }

    @Test
    void loginRequiringCaptchaKeepsBusinessCodeAndMessage() throws Exception {
        when(users.login(any())).thenThrow(new CaptchaRequiredException("请填写图形验证码"));
        MockMvc loginMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        loginMvc.perform(post("/user/login").contentType(APPLICATION_JSON).content("""
                        {"username":"listener","password":"sample123"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(460))
                .andExpect(jsonPath("$.message").value("请填写图形验证码"));
    }

    @Test
    void loginAndResetCodesUseSeparateServices() throws Exception {
        String body = """
                {"phone":"123","code":"456","captchaId":"id","captchaCode":"abc"}
                """;
        mvc.perform(post("/user/send-code").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/user/phone-login").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/password-reset/send-code").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(phoneAuthService).sendCode("123", "id", "abc");
        verify(phoneAuthService).phoneLogin("123", "456", "id", "abc");
        verify(passwordResetService).sendCode("123", "id", "abc");
    }

    @Test
    void resetAndBindingConfirmationsRemainDistinct() throws Exception {
        when(passwordResetService.resetPassword("reset", "sample123")).thenReturn(42L);
        mvc.perform(post("/password-reset/confirm").contentType(APPLICATION_JSON)
                        .content("""
                                {"resetToken":"reset","password":"sample123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value("42"));
        mvc.perform(post("/user/email-bind/confirm").contentType(APPLICATION_JSON)
                        .content("""
                                {"requestId":"request-1","code":"456"}
                                """))
                .andExpect(status().isOk());
        verify(emailBindService).confirm("request-1", "456");
    }

    @Test
    void passwordResetAndEmailBindingKeepTheirOriginalPaths() throws Exception {
        when(passwordResetService.verifyCode("123", "456")).thenReturn("reset");
        when(emailBindService.request("test", "demo@example.com")).thenReturn("request-1");

        mvc.perform(post("/password-reset/verify").contentType(APPLICATION_JSON)
                        .content("""
                                {"phone":"123","code":"456"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resetToken").value("reset"));
        mvc.perform(post("/user/email-bind/request").contentType(APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"test","email":"demo@example.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requestId").value("request-1"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(300));
    }

    @Test
    void captchaSupportsFirstRequestAndReplacementWithoutCaching() throws Exception {
        when(captchas.generate(null)).thenReturn(Map.of("captchaId", "first"));
        when(captchas.generate("first")).thenReturn(Map.of("captchaId", "second", "image", "data:image/png"));

        mvc.perform(get("/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.captchaId").value("first"));
        mvc.perform(get("/captcha").param("previousCaptchaId", "first"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store, no-cache, must-revalidate"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.data.captchaId").value("second"))
                .andExpect(jsonPath("$.data.image").value("data:image/png"));
    }

    @Test
    void refreshReturnsBothRotatedTokens() throws Exception {
        var tokens = new RefreshTokenVO();
        tokens.setAccessToken("access");
        tokens.setRefreshToken("new");
        when(authSessionService.refresh("old")).thenReturn(tokens);

        mvc.perform(post("/auth/refresh").contentType(APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"old"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("access"))
                .andExpect(jsonPath("$.data.refreshToken").value("new"));
    }

    @Test
    void themeSearchPreservesDefaultAndExplicitLimits() throws Exception {
        when(songRecommendationService.searchTheme("night", 12)).thenReturn(new ThemeSearchVO("default", null, List.of()));
        when(songRecommendationService.searchTheme("night", 30)).thenReturn(new ThemeSearchVO("maximum", null, List.of()));

        mvc.perform(post("/recommendations/theme").contentType(APPLICATION_JSON)
                        .content("""
                                {"query":"night"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("default"));
        mvc.perform(post("/recommendations/theme").contentType(APPLICATION_JSON)
                        .content("""
                                {"query":"night","limit":30}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("maximum"));
    }

    @Test
    void themePlaylistSupportsCreateListAndDetail() throws Exception {
        var request = new UserThemePlaylistCreateDTO("mix", "night", List.of(7L, 3L));
        SongVO first = new SongVO();
        first.setId(7L);
        SongVO second = new SongVO();
        second.setId(3L);
        when(playlistService.createThemePlaylist(request))
                .thenReturn(new UserThemePlaylistVO(42L, "mix", "night", 2, null, List.of(first, second)));
        when(playlistService.listThemePlaylists())
                .thenReturn(List.of(new UserThemePlaylistVO(42L, "mix", "night", 2, null, null)));
        when(playlistService.themePlaylistDetail(42L))
                .thenReturn(new UserThemePlaylistVO(42L, "mix", "night", 0, null, List.of()));

        mvc.perform(post("/user/theme-playlists").contentType(APPLICATION_JSON)
                        .content("""
                                {"title":"mix","query":"night","songIds":[7,3]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.songs[0].id").value(7))
                .andExpect(jsonPath("$.data.songs[1].id").value(3));
        mvc.perform(get("/user/theme-playlists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(42))
                .andExpect(jsonPath("$.data[0].songs").doesNotHaveJsonPath());
        mvc.perform(get("/user/theme-playlists/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("mix"))
                .andExpect(jsonPath("$.data.songCount").value(0))
                .andExpect(jsonPath("$.data.songs").isArray())
                .andExpect(jsonPath("$.data.songs").isEmpty());
    }

    @Test
    void invalidSearchLimitAndSongIdsAreRejectedBeforeServiceCalls() throws Exception {
        mvc.perform(post("/recommendations/theme").contentType(APPLICATION_JSON)
                        .content("""
                                {"query":"night","limit":31}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/user/theme-playlists").contentType(APPLICATION_JSON)
                        .content("""
                                {"title":"mix","query":"night","songIds":[0]}
                                """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(songRecommendationService, playlistService);
    }
}
