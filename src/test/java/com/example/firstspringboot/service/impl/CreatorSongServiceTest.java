package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.BoundAudioDTO;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.LyricGenerationService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.CreatorApplicationMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatorSongServiceTest {

    private static final long CREATOR_ID = 42L;
    private static final long OTHER_CREATOR_ID = 99L;

    @Mock
    private SongMapper songMapper;
    @Mock
    private SongLyricMapper songLyricMapper;
    @Mock
    private SongLyricJobMapper songLyricJobMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private CreatorApplicationMapper creatorApplicationMapper;
    @Mock
    private LyricGenerationService lyricGenerationService;
    @Mock
    private FileUploadRecordService fileUploadRecordService;
    @Mock
    private AuditLogService auditLogService;

    @Spy
    private MinioProperties minioProperties = new MinioProperties();

    @InjectMocks
    private CreatorSongServiceImpl service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "creator-song-test");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, SongLyric.class);
        TableInfoHelper.initTableInfo(assistant, CreatorApplication.class);
    }

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                CREATOR_ID, null, List.of(new SimpleGrantedAuthority("ROLE_" + UserRole.CREATOR.name()))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createSongSavesPendingOfflineDefaultsAndEnqueuesLyricJob() {
        CreatorApplication approved = new CreatorApplication();
        approved.setArtistName("晨光乐队");
        when(creatorApplicationMapper.selectOne(any())).thenReturn(approved);
        when(songMapper.insert(any(Song.class))).thenAnswer(inv -> {
            Song s = inv.getArgument(0);
            s.setId(101L);
            return 1;
        });
        when(fileUploadRecordService.prepareAudioForSongCreation(CREATOR_ID, "tmp/2026/12/song.mp3"))
                .thenReturn(new BoundAudioDTO(false, null, 501L, "music-audio",
                        "tmp/2026/12/song.mp3", "songs/2026/12/song.mp3"));
        SongLyricJob enqueued = new SongLyricJob();
        enqueued.setStatus("pending");
        when(lyricGenerationService.enqueueForNewSong(101L)).thenReturn(enqueued);

        var vo = service.createSong(new CreatorSongCreateDTO(
                "  晴朗的一天  ", null, "夏日", "流行", 198,
                "tmp/2026/12/song.mp3", "http://localhost:9000/music-cover/2026/12/c.jpg",
                "  第一行\n第二行  "));

        ArgumentCaptor<Song> songCaptor = ArgumentCaptor.forClass(Song.class);
        verify(songMapper).insert(songCaptor.capture());
        Song inserted = songCaptor.getValue();
        assertThat(inserted.getCreatorId()).isEqualTo(CREATOR_ID);
        assertThat(inserted.getAuditStatus()).isEqualTo(SongAuditStatus.PENDING);
        assertThat(inserted.getPublishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(inserted.getArtist()).isEqualTo("晨光乐队");
        assertThat(inserted.getGenre()).isEqualTo("流行");
        assertThat(inserted.getUrl()).isEqualTo("minio://music-audio/songs/2026/12/song.mp3");

        verify(fileUploadRecordService).completeSongBind(any(BoundAudioDTO.class), org.mockito.ArgumentMatchers.eq(101L));

        ArgumentCaptor<SongLyric> lyricCaptor = ArgumentCaptor.forClass(SongLyric.class);
        verify(songLyricMapper).insert(lyricCaptor.capture());
        assertThat(lyricCaptor.getValue().getSongId()).isEqualTo(101L);
        assertThat(lyricCaptor.getValue().getRawContent()).isEqualTo("第一行\n第二行");
        assertThat(lyricCaptor.getValue().getSource()).isEqualTo("manual");

        verify(lyricGenerationService).enqueueForNewSong(101L);
        assertThat(vo.getId()).isEqualTo(101L);
        assertThat(vo.getLyricJobStatus()).isEqualTo("pending");
    }

    @Test
    void duplicateSongSubmissionReturnsExistingSongWithoutInsertingAgain() {
        Song existing = song(101L, CREATOR_ID, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE);
        when(fileUploadRecordService.prepareAudioForSongCreation(CREATOR_ID, "tmp/2026/12/song.mp3"))
                .thenReturn(new BoundAudioDTO(true, 101L, 501L, "music-audio",
                        "tmp/2026/12/song.mp3", "songs/2026/12/song.mp3"));
        when(songMapper.selectById(101L)).thenReturn(existing);
        when(songLyricJobMapper.findLatestBySongIds(List.of(101L))).thenReturn(List.of());

        var vo = service.createSong(new CreatorSongCreateDTO(
                "重复提交", "歌手", "专辑", "流行", 120, "tmp/2026/12/song.mp3", null, null));

        assertThat(vo.getId()).isEqualTo(101L);
        verify(songMapper, never()).insert(any(Song.class));
        verify(fileUploadRecordService, never()).completeSongBind(any(), any());
    }

    @Test
    void createSongRejectsInvalidAudioKeyAndCoverUrl() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.createSong(new CreatorSongCreateDTO(
                        "测试", "歌手", "专辑", "摇滚", 120, "../secret.mp3", null, null)))
                .withMessageContaining("不合法");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.createSong(new CreatorSongCreateDTO(
                        "测试", "歌手", "专辑", "摇滚", 120, "2026/12/file.exe", null, null)))
                .withMessageContaining("mp3");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.createSong(new CreatorSongCreateDTO(
                        "测试", "歌手", "专辑", "摇滚", 120, "2026/12/song.mp3", "javascript:alert(1)", null)))
                .withMessageContaining("封面地址");

        verifyNoInteractions(songMapper, songLyricMapper, lyricGenerationService);
    }

    @Test
    void listMySongsReturnsPagedItemsWithLatestLyricJobStatus() {
        Song s1 = song(11L, CREATOR_ID, SongAuditStatus.APPROVED, SongPublishStatus.ONLINE);
        Song s2 = song(12L, CREATOR_ID, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE);
        SongLyricJob j1 = new SongLyricJob();
        j1.setSongId(11L);
        j1.setStatus("ready");
        SongLyricJob j2 = new SongLyricJob();
        j2.setSongId(12L);
        j2.setStatus("review");

        when(songMapper.selectCount(any())).thenReturn(2L);
        when(songMapper.selectList(any())).thenReturn(List.of(s1, s2));
        when(songLyricJobMapper.findLatestBySongIds(List.of(11L, 12L))).thenReturn(List.of(j1, j2));

        var page = service.listMySongs(1, 20);

        assertThat(page.getTotal()).isEqualTo(2L);
        assertThat(page.getItems()).hasSize(2);
        assertThat(page.getItems().get(0).getLyricJobStatus()).isEqualTo("ready");
        assertThat(page.getItems().get(1).getLyricJobStatus()).isEqualTo("review");
    }

    @Test
    void updatePublishStatusBlocksOtherCreatorsAndUnapprovedSongs() {
        when(songMapper.selectByIdForUpdate(20L))
                .thenReturn(song(20L, OTHER_CREATOR_ID, SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE));
        assertThatThrownBy(() -> service.updatePublishStatus(20L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE)))
                .isInstanceOf(AccessDeniedException.class);

        when(songMapper.selectByIdForUpdate(21L))
                .thenReturn(song(21L, CREATOR_ID, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE));
        assertThatThrownBy(() -> service.updatePublishStatus(21L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已审核通过");

        Song banned = song(22L, CREATOR_ID, SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE);
        banned.setModerationStatus(SongModerationStatus.BANNED);
        when(songMapper.selectByIdForUpdate(22L)).thenReturn(banned);
        assertThatThrownBy(() -> service.updatePublishStatus(22L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("封禁");

        verify(songMapper, never()).update(isNull(), any());
    }

    @Test
    void resubmitRejectsMissingSongsAndOtherCreatorsBeforeUpdating() {
        var request = new CreatorSongResubmitDTO("修改后的歌名", null, null, null, null, null, null);
        when(songMapper.selectByIdForUpdate(42L))
                .thenReturn(song(42L, OTHER_CREATOR_ID, SongAuditStatus.REJECTED, SongPublishStatus.OFFLINE));

        assertThatThrownBy(() -> service.resubmitSong(42L, request))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.resubmitSong(43L, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("歌曲不存在");
        verify(songMapper, never()).update(isNull(), any());
    }

    @Test
    void resubmitAllowsRejectedNormalSongAndBlocksBannedSong() {
        Song rejected = song(40L, CREATOR_ID, SongAuditStatus.REJECTED, SongPublishStatus.OFFLINE);
        Song resubmitted = song(40L, CREATOR_ID, SongAuditStatus.PENDING, SongPublishStatus.OFFLINE);
        resubmitted.setName("修改后的歌名");
        when(songMapper.selectByIdForUpdate(40L)).thenReturn(rejected);
        when(songMapper.selectById(40L)).thenReturn(resubmitted);
        when(songMapper.update(isNull(), any())).thenReturn(1);
        when(songLyricJobMapper.findLatestBySongIds(List.of(40L))).thenReturn(List.of());

        var vo = service.resubmitSong(40L, new CreatorSongResubmitDTO("修改后的歌名", null, null, null, null, null, null));
        assertThat(vo.getAuditStatus()).isEqualTo(SongAuditStatus.PENDING);
        assertThat(vo.getPublishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        verify(auditLogService).record(eq(CREATOR_ID), any(), eq(AuditTargetType.SONG), eq(40L),
                eq(AuditAction.SONG_RESUBMIT), any(), any(), any());

        Song banned = song(41L, CREATOR_ID, SongAuditStatus.REJECTED, SongPublishStatus.OFFLINE);
        banned.setModerationStatus(SongModerationStatus.BANNED);
        when(songMapper.selectByIdForUpdate(41L)).thenReturn(banned);
        assertThatThrownBy(() -> service.resubmitSong(41L,
                new CreatorSongResubmitDTO("尝试重提", null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("封禁");
    }

    @Test
    void ownerCanToggleApprovedSongPublishStatus() {
        Song offline = song(30L, CREATOR_ID, SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE);
        Song online = song(30L, CREATOR_ID, SongAuditStatus.APPROVED, SongPublishStatus.ONLINE);
        SongLyricJob job = new SongLyricJob();
        job.setSongId(30L);
        job.setStatus("ready");

        when(songMapper.selectByIdForUpdate(30L)).thenReturn(offline);
        when(songMapper.selectById(30L)).thenReturn(online);
        when(songMapper.update(isNull(), any())).thenReturn(1);
        when(songLyricJobMapper.findLatestBySongIds(List.of(30L))).thenReturn(List.of(job));

        var result = service.updatePublishStatus(30L, new CreatorSongStatusDTO(SongPublishStatus.ONLINE));

        assertThat(result.getPublishStatus()).isEqualTo(SongPublishStatus.ONLINE);
        assertThat(result.getLyricJobStatus()).isEqualTo("ready");
        verify(songMapper).update(isNull(), any());
    }

    private static Song song(Long id, Long creatorId, SongAuditStatus audit, SongPublishStatus publish) {
        Song song = new Song();
        song.setId(id);
        song.setName("Song " + id);
        song.setCreatorId(creatorId);
        song.setAuditStatus(audit);
        song.setPublishStatus(publish);
        return song;
    }
}
