package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.utils.StorageFileValidator;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import io.minio.BucketExistsArgs;
import io.minio.CopyObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.http.Method;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MinioStorageServiceImplTest {

    private static final byte[] JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    private static final byte[] WEBP_BYTES = {'R', 'I', 'F', 'F', 12, 0, 0, 0, 'W', 'E', 'B', 'P', 1, 2};
    private static final byte[] SVG_BYTES = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes();

    @Mock
    private MinioClient minioClient;
    @Mock
    private MinioClient presignClient;

    private MinioProperties props;
    private MinioStorageServiceImpl service;

    @BeforeEach
    void setUp() {
        props = new MinioProperties();
        props.setEndpoint("http://minio.internal:9000");
        props.setPublicEndpoint("https://cdn.example.com/");
        props.setPresignExpireSeconds(600);
        service = new MinioStorageServiceImpl();
        ReflectionTestUtils.setField(service, "minioClient", minioClient);
        ReflectionTestUtils.setField(service, "minioPresignClient", presignClient);
        ReflectionTestUtils.setField(service, "minioProperties", props);
    }

    @Test
    void startupCreatesMissingBucketsAndAppliesPublicReadOnlyToCoverAndAvatar() throws Exception {
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);

        service.run(new DefaultApplicationArguments());

        ArgumentCaptor<MakeBucketArgs> madeBuckets = ArgumentCaptor.forClass(MakeBucketArgs.class);
        verify(minioClient, times(3)).makeBucket(madeBuckets.capture());
        assertThat(madeBuckets.getAllValues()).extracting(MakeBucketArgs::bucket)
                .containsExactly("music-audio", "music-cover", "music-avatar");

        ArgumentCaptor<SetBucketPolicyArgs> policies = ArgumentCaptor.forClass(SetBucketPolicyArgs.class);
        verify(minioClient, times(2)).setBucketPolicy(policies.capture());
        List<SetBucketPolicyArgs> applied = policies.getAllValues();
        assertThat(applied).extracting(SetBucketPolicyArgs::bucket)
                .containsExactly("music-cover", "music-avatar");
        assertThat(applied).allSatisfy(policy ->
                assertThat(policy.config())
                        .contains("s3:GetObject")
                        .contains("arn:aws:s3:::" + policy.bucket() + "/*"));
    }

    @Test
    void startupFailureDoesNotAbortWhenFailFastIsDisabled() throws Exception {
        props.setFailFast(false);
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenThrow(new RuntimeException("offline"));

        service.run(new DefaultApplicationArguments());

        props.setFailFast(true);
        assertThatThrownBy(() -> service.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MinIO");
    }

    @Test
    void uploadsValidImagesToExpectedBucketAndReturnsPublicUrl() throws Exception {
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);

        FileUploadVO avatar = service.uploadImage(
                new MockMultipartFile("file", "me.jpg", "image/jpeg", JPEG_BYTES), ImageCategory.AVATAR);
        FileUploadVO cover = service.uploadImage(
                new MockMultipartFile("file", "cover.webp", "image/webp", WEBP_BYTES), ImageCategory.COVER);
        FileUploadVO png = service.uploadImage(
                new MockMultipartFile("file", "pic.png", "image/png; charset=binary", PNG_BYTES), ImageCategory.COVER);

        assertThat(avatar.getBucket()).isEqualTo("music-avatar");
        assertThat(avatar.getObjectKey()).endsWith(".jpg");
        assertThat(avatar.getContentType()).isEqualTo("image/jpeg");
        assertThat(avatar.getUrl()).isEqualTo("https://cdn.example.com/music-avatar/" + avatar.getObjectKey());

        assertThat(cover.getBucket()).isEqualTo("music-cover");
        assertThat(cover.getObjectKey()).endsWith(".webp");
        assertThat(cover.getContentType()).isEqualTo("image/webp");

        assertThat(png.getObjectKey()).endsWith(".png");
        assertThat(png.getContentType()).isEqualTo("image/png");

        verify(minioClient, times(3)).putObject(any(PutObjectArgs.class));
        // 首次调用初始化后应缓存结果，避免每次上传重复检查桶。
        verify(minioClient, times(3)).bucketExists(any(BucketExistsArgs.class));
    }

    @Test
    void rejectsOversizedDisguisedOrUnsupportedImages() throws Exception {
        byte[] oversized = new byte[(int) StorageFileValidator.MAX_IMAGE_BYTES + 1];
        System.arraycopy(JPEG_BYTES, 0, oversized, 0, JPEG_BYTES.length);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.uploadImage(
                        new MockMultipartFile("file", "big.jpg", "image/jpeg", oversized), ImageCategory.COVER))
                .withMessageContaining("5MB");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.uploadImage(
                        new MockMultipartFile("file", "evil.svg", "image/svg+xml", SVG_BYTES), ImageCategory.AVATAR));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.uploadImage(
                        new MockMultipartFile("file", "fake.jpg", "image/jpeg", PNG_BYTES), ImageCategory.COVER))
                .withMessageContaining("不匹配");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.uploadImage(
                        new MockMultipartFile("file", "empty.png", "image/png", new byte[0]), ImageCategory.COVER));

        verify(minioClient, never()).putObject(any(PutObjectArgs.class));
    }

    @Test
    void generatesPresignedPutUrlForAllowedAudioFormats() throws Exception {
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(presignClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
                .thenReturn("https://cdn.example.com/music-audio/signed-put");

        PresignUploadVO mp3 = service.presignAudioUpload(
                new AudioPresignDTO("track.mp3", 12_345_678L, "audio/mpeg"));
        PresignUploadVO flac = service.presignAudioUpload(
                new AudioPresignDTO("../dir/song.FLAC", StorageFileValidator.MAX_AUDIO_BYTES, "audio/flac"));
        PresignUploadVO wav = service.presignAudioUpload(
                new AudioPresignDTO("demo.wav", 1024L, null));

        assertThat(mp3.getUploadUrl()).isEqualTo("https://cdn.example.com/music-audio/signed-put");
        assertThat(mp3.getMethod()).isEqualTo("PUT");
        assertThat(mp3.getBucket()).isEqualTo("music-audio");
        assertThat(mp3.getObjectKey()).startsWith("tmp/").endsWith(".mp3");
        assertThat(mp3.getExpiresInSeconds()).isEqualTo(600);
        assertThat(mp3.getMaxSizeBytes()).isEqualTo(StorageFileValidator.MAX_AUDIO_BYTES);

        assertThat(flac.getObjectKey()).endsWith(".flac").doesNotContain("..");
        assertThat(wav.getContentType()).isEqualTo("audio/wav");

        ArgumentCaptor<GetPresignedObjectUrlArgs> captor = ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);
        verify(presignClient, times(3)).getPresignedObjectUrl(captor.capture());
        assertThat(captor.getAllValues().get(0).method()).isEqualTo(Method.PUT);
        assertThat(captor.getAllValues().get(0).expiry()).isEqualTo((int) TimeUnit.SECONDS.toSeconds(600));
    }

    @Test
    void rejectsInvalidAudioFormatsMimeMismatchAndOversizedFiles() throws Exception {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioUpload(
                        new AudioPresignDTO("track.mp3", StorageFileValidator.MAX_AUDIO_BYTES + 1, "audio/mpeg")))
                .withMessageContaining("50MB");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioUpload(
                        new AudioPresignDTO("script.exe", 1024L, "application/octet-stream")))
                .withMessageContaining("mp3");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioUpload(
                        new AudioPresignDTO("track.mp3", 1024L, "audio/wav")))
                .withMessageContaining("不匹配");

        verify(presignClient, never()).getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class));
    }

    @Test
    void generatesPresignedGetUrlForAudioReadAndRejectsTraversal() throws Exception {
        when(presignClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
                .thenReturn("https://cdn.example.com/music-audio/signed-get");

        String url = service.presignAudioRead("music-audio", "2026/12/track.mp3");
        assertThat(url).isEqualTo("https://cdn.example.com/music-audio/signed-get");

        ArgumentCaptor<GetPresignedObjectUrlArgs> captor = ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);
        verify(presignClient).getPresignedObjectUrl(captor.capture());
        assertThat(captor.getValue().method()).isEqualTo(Method.GET);
        assertThat(captor.getValue().expiry()).isEqualTo((int) TimeUnit.SECONDS.toSeconds(600));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioRead("music-audio", "../secret.mp3"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioRead("music-audio", "dir\\track.mp3"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioRead(" ", "track.mp3"));
    }

    @Test
    void generatesPresignedGetUrlWithCustomPlaybackExpiry() throws Exception {
        when(presignClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
                .thenReturn("https://cdn.example.com/music-audio/signed-play");

        String url = service.presignAudioRead("music-audio", "2026/12/track.mp3", 900);
        assertThat(url).isEqualTo("https://cdn.example.com/music-audio/signed-play");

        ArgumentCaptor<GetPresignedObjectUrlArgs> captor = ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);
        verify(presignClient).getPresignedObjectUrl(captor.capture());
        assertThat(captor.getValue().method()).isEqualTo(Method.GET);
        assertThat(captor.getValue().expiry()).isEqualTo(900);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.presignAudioRead("music-audio", "2026/12/track.mp3", 0));
    }

    @Test
    void statCopyAndDeleteDelegateToMinioClient() throws Exception {
        io.minio.StatObjectResponse statResp = org.mockito.Mockito.mock(io.minio.StatObjectResponse.class);
        when(statResp.size()).thenReturn(4096L);
        when(statResp.etag()).thenReturn("\"abc123\"");
        when(statResp.contentType()).thenReturn("audio/mpeg");
        when(minioClient.statObject(any(io.minio.StatObjectArgs.class))).thenReturn(statResp);

        var stat = service.statObject("music-audio", "tmp/2026/12/a.mp3");
        assertThat(stat.getSize()).isEqualTo(4096L);
        assertThat(stat.getEtag()).isEqualTo("abc123");

        service.copyObject("music-audio", "tmp/2026/12/a.mp3", "music-audio", "songs/2026/12/a.mp3");
        verify(minioClient).copyObject(any(io.minio.CopyObjectArgs.class));

        service.deleteObject("music-audio", "tmp/2026/12/a.mp3");
        verify(minioClient).removeObject(any(io.minio.RemoveObjectArgs.class));
    }

    @Test
    void downloadAndCopyPinTheSameSourceEtag() throws Exception {
        byte[] audio = {1, 2, 3};
        GetObjectResponse response = new GetObjectResponse(
                new okhttp3.Headers.Builder().build(), "music-audio", null, "tmp/track.mp3",
                new ByteArrayInputStream(audio));
        when(minioClient.getObject(any(GetObjectArgs.class))).thenReturn(response);

        var snapshot = service.downloadToTempFile("music-audio", "tmp/track.mp3", "track-etag");
        try {
            assertThat(Files.readAllBytes(snapshot)).isEqualTo(audio);
        } finally {
            Files.deleteIfExists(snapshot);
        }
        service.copyObject("music-audio", "tmp/track.mp3", "music-audio", "songs/track.mp3", "track-etag");

        ArgumentCaptor<GetObjectArgs> read = ArgumentCaptor.forClass(GetObjectArgs.class);
        ArgumentCaptor<CopyObjectArgs> copy = ArgumentCaptor.forClass(CopyObjectArgs.class);
        verify(minioClient).getObject(read.capture());
        verify(minioClient).copyObject(copy.capture());
        assertThat(read.getValue().matchETag()).isEqualTo("\"track-etag\"");
        assertThat(copy.getValue().source().matchETag()).isEqualTo(read.getValue().matchETag());
    }

    @Test
    void wrapsPutObjectFailureAsBusinessException() throws Exception {
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(minioClient.putObject(any(PutObjectArgs.class))).thenThrow(new RuntimeException("connection reset"));

        assertThatThrownBy(() -> service.uploadImage(
                new MockMultipartFile("file", "pic.png", "image/png", PNG_BYTES), ImageCategory.COVER))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上传失败");
    }
}
