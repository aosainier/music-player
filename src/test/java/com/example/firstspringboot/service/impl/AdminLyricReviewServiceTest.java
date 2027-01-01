package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.service.AdminLyricReviewService;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.StorageService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.AdminLyricApproveDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.LyricJobStageMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.dto.AudioVersionDTO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminLyricReviewServiceTest {

    private static final String VALID_LRC = "[00:01.00]第一句歌词\n[00:05.00]第二句歌词";
    private static final String EDITED_LRC = "[00:01.20]修正第一句\n[00:05.50]修正第二句";

    @Mock
    private SongLyricJobMapper songLyricJobMapper;
    @Mock
    private LyricJobStageMapper stages;
    @Mock
    private SongLyricMapper songLyricMapper;
    @Mock
    private SongMapper songMapper;
    @Mock
    private LyricAudioService lyricAudioService;
    @Mock
    private LyricEditorialService lyricEditorialService;
    @Mock
    private StorageService storageService;
    @Mock
    private ObjectProvider<StorageService> storageServiceProvider;

    private AdminLyricReviewService service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "admin-lyric-review-test");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, SongLyric.class);
    }

    @BeforeEach
    void setUp() {
        service = new AdminLyricReviewServiceImpl(
                songLyricJobMapper, stages,
                songLyricMapper, songMapper,
                lyricAudioService, new AudioPreviewUrlResolver(storageServiceProvider),
                lyricEditorialService, null);
    }

    @Test
    void listReviewQueueReturnsSongInfoPreviewUrlAndFallbackLyric() {
        SongLyricJob job1 = reviewJob(101L, 10L, "ver1", VALID_LRC);
        SongLyricJob job2 = reviewJob(102L, 11L, "ver2", null);

        Song song1 = song(10L, "晴天", "minio://music-audio/2026/12/a.mp3");
        Song song2 = song(11L, "雨夜", "/uploads/music/b.mp3");

        SongLyric stored2 = new SongLyric();
        stored2.setSongId(11L);
        stored2.setLrcContent("[00:02.00]冲突原歌词");
        stored2.setRawContent("人工参考文本");
        stored2.setLyricOffset(1.5);

        when(songLyricJobMapper.countLatestReviewJobs()).thenReturn(2L);
        when(songLyricJobMapper.findLatestReviewJobs(0L, 20)).thenReturn(List.of(job1, job2));
        when(songMapper.selectBatchIds(List.of(10L, 11L))).thenReturn(List.of(song1, song2));
        when(songLyricMapper.selectBatchIds(List.of(10L, 11L))).thenReturn(List.of(stored2));
        when(storageServiceProvider.getIfAvailable()).thenReturn(storageService);
        when(storageService.presignAudioRead("music-audio", "2026/12/a.mp3"))
                .thenReturn("https://cdn/signed/a.mp3");

        var page = service.listReviewQueue(1, 20);

        assertThat(page.getTotal()).isEqualTo(2L);
        var first = page.getItems().get(0);
        assertThat(first.getSongName()).isEqualTo("晴天");
        assertThat(first.getPreviewUrl()).isEqualTo("https://cdn/signed/a.mp3");
        assertThat(first.getLrcContent()).isEqualTo(VALID_LRC);
        assertThat(first.getLyricOffset()).isEqualTo(0.0);

        var second = page.getItems().get(1);
        assertThat(second.getSongName()).isEqualTo("雨夜");
        assertThat(second.getPreviewUrl()).isEqualTo("/admin/songs/11/local-audio");
        assertThat(second.getLrcContent()).isEqualTo("[00:02.00]冲突原歌词");
        assertThat(second.getReferenceText()).isEqualTo("人工参考文本");
        assertThat(second.getLyricOffset()).isEqualTo(1.5);
    }

    @Test
    void approveWithEditedLrcUsesVersionPublisherAndUpdatesJob() {
        SongLyricJob job = reviewJob(101L, 10L, "ver-cur", VALID_LRC);
        Song song = song(10L, "晴天", "/uploads/music/a.mp3");
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song);
        when(songLyricJobMapper.findLatestBySongId(10L)).thenReturn(job);
        when(songLyricMapper.selectById(10L)).thenReturn(null);
        when(songLyricJobMapper.approveReviewJob(101L, EDITED_LRC, "修正第一句\n修正第二句")).thenReturn(1);
        when(lyricAudioService.resolve(10L)).thenReturn(new AudioVersionDTO(null, "ver-cur"));

        var vo = service.approve(10L, new AdminLyricApproveDTO(EDITED_LRC, 0.5,
                job.getId(), AdminLyricReviewServiceImpl.reviewRevision(job, null)));

        assertThat(vo.getSongId()).isEqualTo(10L);
        assertThat(vo.getStatus()).isEqualTo(LyricConstants.READY);
        assertThat(vo.getLrc()).isEqualTo(EDITED_LRC);
        assertThat(vo.getLyricOffset()).isEqualTo(0.5);

        verify(lyricEditorialService).publishApprovedDraft(song, null, EDITED_LRC, 0.5);
    }

    @Test
    void rejectReviewOpenedBeforeAnotherEditorPublished() {
        SongLyricJob job = reviewJob(101L, 10L, "ver1", VALID_LRC);
        var snapshot = AdminLyricReviewServiceImpl.reviewRevision(job, null);
        Song song = song(10L, "晴天", "/uploads/music/a.mp3");
        SongLyric published = new SongLyric();
        published.setSongId(10L);
        published.setLrcContent(EDITED_LRC);
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song);
        when(songLyricJobMapper.findLatestBySongId(10L)).thenReturn(job);
        when(songLyricMapper.selectById(10L)).thenReturn(published);
        assertThatThrownBy(() -> service.approve(10L,
                new AdminLyricApproveDTO(VALID_LRC, 0.0, job.getId(), snapshot)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("重新加载");
        verify(songLyricJobMapper, never()).approveReviewJob(any(), any(), any());
    }

    @Test
    void approveWithNullBodyConfirmsExistingDraftAndUpdatesExistingLyric() {
        SongLyricJob job = reviewJob(101L, 10L, "ver1", VALID_LRC);
        SongLyric existing = new SongLyric();
        existing.setSongId(10L);
        existing.setLyricOffset(-0.3);

        Song song = song(10L, "晴天", "/uploads/music/a.mp3");
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song);
        when(songLyricJobMapper.findLatestBySongId(10L)).thenReturn(job);
        when(songLyricMapper.selectById(10L)).thenReturn(existing);
        when(songLyricJobMapper.approveReviewJob(101L, VALID_LRC, "第一句歌词\n第二句歌词")).thenReturn(1);
        when(lyricAudioService.resolve(10L)).thenReturn(new AudioVersionDTO(null, "ver1"));

        var vo = service.approve(10L, null);

        assertThat(vo.getStatus()).isEqualTo(LyricConstants.READY);
        assertThat(vo.getLrc()).isEqualTo(VALID_LRC);
        assertThat(vo.getLyricOffset()).isEqualTo(-0.3);
        verify(lyricEditorialService).publishApprovedDraft(song, existing, VALID_LRC, -0.3);
    }

    @Test
    void approveRejectsInvalidLrcNonReviewJobOrMissingSong() {
        when(songMapper.selectByIdForUpdate(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.approve(99L, new AdminLyricApproveDTO(VALID_LRC, 0.0, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song(10L, "晴天", "/uploads/music/a.mp3"));
        SongLyricJob readyJob = reviewJob(101L, 10L, "ver1", VALID_LRC);
        readyJob.setStatus(LyricConstants.READY);
        when(songLyricJobMapper.findLatestBySongId(10L)).thenReturn(readyJob);
        assertThatThrownBy(() -> service.approve(10L, new AdminLyricApproveDTO(VALID_LRC, 0.0, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("复核");

        SongLyricJob reviewJob = reviewJob(102L, 10L, "ver1", VALID_LRC);
        when(songLyricJobMapper.findLatestBySongId(10L)).thenReturn(reviewJob);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.approve(10L, new AdminLyricApproveDTO("没有时间戳的歌词", 0.0, null, null)))
                .withMessageContaining("时间戳");

        verify(songLyricJobMapper, never()).approveReviewJob(any(), any(), any());
    }

    @Test
    void listsActionableFailureAndAllowsCurrentTaskRetryOrTransfer() {
        SongLyricJob failed = reviewJob(101L, 10L, "ver1", null);
        failed.setStatus("failed");
        failed.setFailureReason("WORKER_TIMEOUT");
        Song song = song(10L, "晴天", "/uploads/music/a.mp3");
        when(songLyricJobMapper.countLatestFailedJobs()).thenReturn(1L);
        when(songLyricJobMapper.findLatestFailedJobs(0L, 20)).thenReturn(List.of(failed));
        when(songMapper.selectBatchIds(List.of(10L))).thenReturn(List.of(song));
        when(songLyricJobMapper.findById(101L)).thenReturn(failed);
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song);
        when(lyricAudioService.resolve(10L)).thenReturn(new AudioVersionDTO(null, "ver1"));
        when(songLyricJobMapper.retryLatestFailedJob(101L)).thenReturn(1);
        when(songLyricJobMapper.transferLatestFailedJob(101L)).thenReturn(1);

        assertThat(service.listFailedQueue(1, 20).getItems()).singleElement().satisfies(item -> {
            assertThat(item.getSongName()).isEqualTo("晴天");
            assertThat(item.getFailureReason()).contains("超时");
        });
        service.retryFailedJob(101L);
        service.transferFailedJob(101L);
        verify(songLyricJobMapper).retryLatestFailedJob(101L);
        verify(songLyricJobMapper).transferLatestFailedJob(101L);
    }

    @Test
    void rejectsRetryWhenAudioChangedOrTaskDisappeared() {
        SongLyricJob failed = reviewJob(101L, 10L, "ver1", null);
        failed.setStatus("failed");
        when(songLyricJobMapper.findById(101L)).thenReturn(failed);
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song(10L, "晴天", "/uploads/music/a.mp3"));
        when(lyricAudioService.resolve(10L)).thenReturn(new AudioVersionDTO(null, "ver2"));

        assertThatThrownBy(() -> service.retryFailedJob(101L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("版本");
        assertThatThrownBy(() -> service.transferFailedJob(101L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("已变化");
        verify(songLyricJobMapper, never()).retryLatestFailedJob(any());
    }

    private static SongLyricJob reviewJob(Long id, Long songId, String version, String lrc) {
        SongLyricJob job = new SongLyricJob();
        job.setId(id);
        job.setSongId(songId);
        job.setAudioVersion(version);
        job.setStatus(LyricConstants.REVIEW);
        job.setAttempts(2);
        job.setLrcContent(lrc);
        return job;
    }

    private static Song song(Long id, String name, String url) {
        Song song = new Song();
        song.setId(id);
        song.setName(name);
        song.setArtist("歌手");
        song.setUrl(url);
        return song;
    }
}
