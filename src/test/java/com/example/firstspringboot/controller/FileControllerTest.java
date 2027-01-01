package com.example.firstspringboot.controller;

import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.vo.AudioVerifyVO;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FileController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class FileControllerTest {

    private static final long ACCOUNT_ID = 42L;
    private static final String TOKEN = "file-test-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private StorageService storageService;
    @MockitoBean
    private FileUploadRecordService fileUploadRecordService;

    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        MockMultipartFile image = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3});
        mvc.perform(multipart("/file/upload").file(image))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(post("/file/presign-audio")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"song.mp3","fileSize":1024,"contentType":"audio/mpeg"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(sessions, users, storageService);
    }

    @Test
    void authenticatedUserCanUploadImageAndInvalidCategoryReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.USER);
        MockMultipartFile image = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3});
        when(storageService.uploadImage(any(), eq(ImageCategory.AVATAR)))
                .thenReturn(new FileUploadVO("http://localhost:9000/music-avatar/2026/12/x.png",
                        "music-avatar", "2026/12/x.png", "image/png", 3));

        mvc.perform(multipart("/file/upload").file(image).param("category", "avatar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bucket").value("music-avatar"))
                .andExpect(jsonPath("$.data.url").value("http://localhost:9000/music-avatar/2026/12/x.png"));

        mvc.perform(multipart("/file/upload").file(image).param("category", "exe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void regularUserCannotPresignAudioUpload() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(post("/file/presign-audio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"song.mp3","fileSize":1024,"contentType":"audio/mpeg"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(storageService);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CREATOR", "ADMIN"})
    void creatorAndAdminCanPresignAudioUpload(UserRole role) throws Exception {
        authenticateAs(role);
        when(fileUploadRecordService.presignAudio(new AudioPresignDTO("song.mp3", 1024L, "audio/mpeg")))
                .thenReturn(new PresignUploadVO(
                        "http://localhost:9000/music-audio/signed-url",
                        "music-audio",
                        "tmp/2026/12/test.mp3",
                        "PUT",
                        "audio/mpeg",
                        600,
                        50L * 1024 * 1024,
                        "http://localhost:9000/music-audio/tmp/2026/12/test.mp3"));

        mvc.perform(post("/file/presign-audio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"song.mp3","fileSize":1024,"contentType":"audio/mpeg"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.method").value("PUT"))
                .andExpect(jsonPath("$.data.uploadUrl").value("http://localhost:9000/music-audio/signed-url"));

        verify(fileUploadRecordService).presignAudio(new AudioPresignDTO("song.mp3", 1024L, "audio/mpeg"));
    }

    @Test
    void verifyAudioIsRestrictedToCreatorAndAdmin() throws Exception {
        mvc.perform(post("/file/verify-audio")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"objectKey\":\"tmp/2026/12/test.mp3\"}"))
                .andExpect(status().isForbidden());

        authenticateAs(UserRole.USER);
        mvc.perform(post("/file/verify-audio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"objectKey\":\"tmp/2026/12/test.mp3\"}"))
                .andExpect(status().isForbidden());

        authenticateAs(UserRole.CREATOR);
        when(fileUploadRecordService.verifyUploadedAudio("tmp/2026/12/test.mp3"))
                .thenReturn(new AudioVerifyVO(1L, "music-audio", "tmp/2026/12/test.mp3",
                        1024L, "etag-1", FileUploadStatus.VERIFIED));

        mvc.perform(post("/file/verify-audio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"objectKey\":\"tmp/2026/12/test.mp3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VERIFIED"))
                .andExpect(jsonPath("$.data.actualSize").value(1024));
    }

    @Test
    void invalidPresignPayloadReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.CREATOR);

        mvc.perform(post("/file/presign-audio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"","fileSize":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(storageService);
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }
}
