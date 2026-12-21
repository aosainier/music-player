package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.vo.FileUploadVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalStorageServiceTest {

    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    @TempDir
    Path tempUploads;

    @Test
    void storesValidatedImageUnderLocalUploadsDirectory() {
        LocalStorageService service = new LocalStorageService(tempUploads);
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", PNG_BYTES);

        FileUploadVO result = service.uploadImage(file, ImageCategory.COVER);

        assertThat(result.url()).startsWith("/uploads/cover/").endsWith(".png");
        assertThat(Files.exists(tempUploads.resolve("cover").resolve(result.objectKey()))).isTrue();
    }

    @Test
    void presignAudioReportsClearMessageInLocalFallbackMode() {
        LocalStorageService service = new LocalStorageService(tempUploads);

        assertThatThrownBy(() -> service.presignAudioUpload(
                new AudioPresignDTO("song.mp3", 1024L, "audio/mpeg")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("MinIO");
    }

    @Test
    void presignAudioReadReturnsLocalPathAndRejectsTraversal() {
        LocalStorageService service = new LocalStorageService(tempUploads);

        assertThat(service.presignAudioRead("local-audio", "demo.mp3"))
                .isEqualTo("/uploads/music/demo.mp3");

        assertThatThrownBy(() -> service.presignAudioRead("local-audio", "../secret.mp3"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.presignAudioRead("local-audio", "/abs.mp3"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.presignAudioRead("local-audio", "a\\b.mp3"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
