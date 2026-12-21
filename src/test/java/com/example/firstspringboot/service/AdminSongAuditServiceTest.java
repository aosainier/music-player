package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.AdminSongAuditDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.AdminSongUnbanDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSongAuditServiceTest {

    private static final long ADMIN_ID = 1L;

    @Mock
    private SongMapper songMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private StorageService storageService;
    @Mock
    private ObjectProvider<StorageService> storageServiceProvider;
    @Mock
    private AuditLogService auditLogService;

    private AdminSongAuditService service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "admin-song-audit-test");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, User.class);
    }

    @BeforeEach
    void setUp() {
        AudioPreviewUrlResolver resolver = new AudioPreviewUrlResolver(storageServiceProvider);
        service = new AdminSongAuditService(songMapper, userMapper, resolver, auditLogService);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                ADMIN_ID, null, List.of(new SimpleGrantedAuthority("ROLE_" + UserRole.ADMIN.name()))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listPendingSongsReturnsCreatorDetailsCoverAndResolvedPreviewUrl() {
        Song minioSong = pendingSong(1L, 10L, "minio://music-audio/2026/12/a.mp3", "https://cdn/cover/a.jpg");
        Song localSong = pendingSong(2L, 11L, "/uploads/music/local.mp3", "/uploads/cover/b.jpg");

        User creator = new User();
        creator.setId(10L);
        creator.setUsername("alice");
        creator.setNickname("Alice");
        creator.setAvatar("https://cdn/avatar/alice.png");

        when(songMapper.selectCount(any())).thenReturn(2L);
        when(songMapper.selectList(any())).thenReturn(List.of(minioSong, localSong));
        when(userMapper.selectBatchIds(List.of(10L, 11L))).thenReturn(List.of(creator));
        when(storageServiceProvider.getIfAvailable()).thenReturn(storageService);
        when(storageService.presignAudioRead("music-audio", "2026/12/a.mp3"))
                .thenReturn("https://cdn/music-audio/2026/12/a.mp3?sig=123");

        var page = service.listPendingSongs(1, 20);

        assertThat(page.total()).isEqualTo(2L);
        assertThat(page.items()).hasSize(2);

        var first = page.items().get(0);
        assertThat(first.previewUrl()).isEqualTo("https://cdn/music-audio/2026/12/a.mp3?sig=123");
        assertThat(first.cover()).isEqualTo("https://cdn/cover/a.jpg");
        assertThat(first.creatorUsername()).isEqualTo("alice");
        assertThat(first.creatorNickname()).isEqualTo("Alice");
        assertThat(first.creatorAvatar()).isEqualTo("https://cdn/avatar/alice.png");

        var second = page.items().get(1);
        assertThat(second.previewUrl()).isEqualTo("/admin/songs/2/local-audio");
        assertThat(second.creatorUsername()).isNull();
    }

    @Test
    void approveSongSetsApprovedAndOnline() {
        Song pending = pendingSong(5L, 10L, "/uploads/music/s.mp3", null);
        Song approved = pendingSong(5L, 10L, "/uploads/music/s.mp3", null);
        approved.setAuditStatus(SongAuditStatus.APPROVED);
        approved.setPublishStatus(SongPublishStatus.ONLINE);
        approved.setAuditRemark("审核通过");

        when(songMapper.selectByIdForUpdate(5L)).thenReturn(pending);
        when(songMapper.selectById(5L)).thenReturn(approved);
        when(songMapper.update(isNull(), any())).thenReturn(1);

        var result = service.auditSong(5L, new AdminSongAuditDTO(true, "  审核通过  "));

        assertThat(result.auditStatus()).isEqualTo(SongAuditStatus.APPROVED);
        assertThat(result.publishStatus()).isEqualTo(SongPublishStatus.ONLINE);
        assertThat(result.auditRemark()).isEqualTo("审核通过");
        verify(songMapper).update(isNull(), any());
        verify(auditLogService).record(eq(ADMIN_ID), any(), eq(AuditTargetType.SONG), eq(5L),
                eq(AuditAction.SONG_AUDIT_APPROVE), any(), any(), eq("审核通过"));
    }

    @Test
    void duplicateApprovalWhenConditionalUpdateReturnsZeroThrowsAndSkipsAuditLog() {
        Song pending = pendingSong(5L, 10L, "/uploads/music/s.mp3", null);
        when(songMapper.selectByIdForUpdate(5L)).thenReturn(pending);
        when(songMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.auditSong(5L, new AdminSongAuditDTO(true, "通过")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已变化");
        verify(auditLogService, never()).record(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void auditRejectsBannedSongAndBanUnbanManageStateWithAuditLogs() {
        Song banned = pendingSong(7L, 10L, "/uploads/music/s.mp3", null);
        banned.setModerationStatus(SongModerationStatus.BANNED);
        when(songMapper.selectByIdForUpdate(7L)).thenReturn(banned);

        assertThatThrownBy(() -> service.auditSong(7L, new AdminSongAuditDTO(true, "通过")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("封禁");

        // 封禁正常上架歌曲
        Song online = pendingSong(8L, 10L, "/uploads/music/s.mp3", null);
        online.setAuditStatus(SongAuditStatus.APPROVED);
        online.setPublishStatus(SongPublishStatus.ONLINE);
        when(songMapper.selectByIdForUpdate(8L)).thenReturn(online);
        when(songMapper.update(isNull(), any())).thenReturn(1);

        var bannedResult = service.banSong(8L, new AdminSongBanDTO("严重侵权"));
        assertThat(bannedResult.moderationStatus()).isEqualTo(SongModerationStatus.BANNED);
        assertThat(bannedResult.publishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(bannedResult.banReason()).isEqualTo("严重侵权");
        assertThat(bannedResult.bannedBy()).isEqualTo(ADMIN_ID);
        verify(auditLogService).record(eq(ADMIN_ID), any(), eq(AuditTargetType.SONG), eq(8L),
                eq(AuditAction.SONG_BAN), any(), any(), eq("严重侵权"));

        // 解封后回到待审核、离线
        when(songMapper.selectByIdForUpdate(8L)).thenReturn(bannedResultAsEntity(8L));
        var unbannedResult = service.unbanSong(8L, new AdminSongUnbanDTO("申诉通过"));
        assertThat(unbannedResult.moderationStatus()).isEqualTo(SongModerationStatus.NORMAL);
        assertThat(unbannedResult.auditStatus()).isEqualTo(SongAuditStatus.PENDING);
        assertThat(unbannedResult.publishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(unbannedResult.banReason()).isNull();
        verify(auditLogService).record(eq(ADMIN_ID), any(), eq(AuditTargetType.SONG), eq(8L),
                eq(AuditAction.SONG_UNBAN), any(), any(), eq("申诉通过"));
    }

    private static Song bannedResultAsEntity(Long id) {
        Song song = pendingSong(id, 10L, "/uploads/music/s.mp3", null);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.OFFLINE);
        song.setModerationStatus(SongModerationStatus.BANNED);
        song.setBanReason("严重侵权");
        return song;
    }

    @Test
    void rejectSongRequiresRemarkAndSetsRejectedOffline() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.auditSong(5L, new AdminSongAuditDTO(false, "  ")))
                .withMessageContaining("原因");
        verify(songMapper, never()).update(isNull(), any());

        Song pending = pendingSong(5L, 10L, "/uploads/music/s.mp3", null);
        when(songMapper.selectByIdForUpdate(5L)).thenReturn(pending);
        when(songMapper.update(isNull(), any())).thenReturn(1);

        var result = service.auditSong(5L, new AdminSongAuditDTO(false, "音质不达标"));

        assertThat(result.auditStatus()).isEqualTo(SongAuditStatus.REJECTED);
        assertThat(result.publishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(result.auditRemark()).isEqualTo("音质不达标");
    }

    @Test
    void rejectsMissingOrAlreadyAuditedSongs() {
        when(songMapper.selectByIdForUpdate(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.auditSong(99L, new AdminSongAuditDTO(true, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        Song audited = pendingSong(6L, 10L, "/uploads/music/s.mp3", null);
        audited.setAuditStatus(SongAuditStatus.APPROVED);
        when(songMapper.selectByIdForUpdate(6L)).thenReturn(audited);
        assertThatThrownBy(() -> service.auditSong(6L, new AdminSongAuditDTO(false, "重复驳回")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已审核");
    }

    private static Song pendingSong(Long id, Long creatorId, String url, String cover) {
        Song song = new Song();
        song.setId(id);
        song.setName("Song " + id);
        song.setArtist("Artist");
        song.setCreatorId(creatorId);
        song.setUrl(url);
        song.setCover(cover);
        song.setAuditStatus(SongAuditStatus.PENDING);
        song.setPublishStatus(SongPublishStatus.OFFLINE);
        return song;
    }
}
