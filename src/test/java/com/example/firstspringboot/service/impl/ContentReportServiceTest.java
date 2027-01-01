package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.ContentReportService;
import com.example.firstspringboot.service.LyricService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.AdminReportHandleDTO;
import com.example.firstspringboot.dto.ContentReportCreateDTO;
import com.example.firstspringboot.entity.ContentReport;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongComment;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.ContentReportMapper;
import com.example.firstspringboot.mapper.SongCommentMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.vo.LyricVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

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
class ContentReportServiceTest {

    private static final long USER_ID = 42L;
    private static final long ADMIN_ID = 1L;

    @Mock
    private ContentReportMapper contentReportMapper;
    @Mock
    private SongMapper songMapper;
    @Mock
    private SongCommentMapper songCommentMapper;
    @Mock
    private LyricService lyricService;
    @Mock
    private UserMapper userMapper;
    @Mock
    private AuditLogService auditLogService;

    private ContentReportService service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "content-report-test");
        TableInfoHelper.initTableInfo(assistant, ContentReport.class);
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, SongComment.class);
        TableInfoHelper.initTableInfo(assistant, User.class);
    }

    @BeforeEach
    void setUp() {
        service = new ContentReportServiceImpl(contentReportMapper, songMapper, songCommentMapper,
                lyricService, userMapper, auditLogService);
        loginAs(USER_ID, UserRole.USER);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submitReportValidatesTargetsAndPreventsDuplicates() {
        when(songMapper.selectById(10L)).thenReturn(song(10L, SongPublishStatus.ONLINE));
        when(contentReportMapper.exists(any())).thenReturn(false);
        when(contentReportMapper.insert(any(ContentReport.class))).thenAnswer(inv -> {
            ContentReport r = inv.getArgument(0);
            assertThat(r.getTargetEvidence()).isEqualTo("《测试歌》 - 歌手A");
            r.setId(100L);
            return 1;
        });

        var vo = service.submitReport(new ContentReportCreateDTO(ContentReportTargetType.SONG, 10L, "  侵犯版权  "));
        assertThat(vo.getId()).isEqualTo(100L);
        assertThat(vo.getStatus()).isEqualTo(ContentReportStatus.PENDING);
        assertThat(vo.getReason()).isEqualTo("侵犯版权");

        // 重复待处理举报被拒绝
        when(contentReportMapper.exists(any())).thenReturn(true);
        assertThatThrownBy(() -> service.submitReport(
                new ContentReportCreateDTO(ContentReportTargetType.SONG, 10L, "再次举报")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已举报");

        // 已删除评论不能举报
        SongComment deleted = new SongComment();
        deleted.setId(55L);
        deleted.setContent(SongComment.DELETED_CONTENT);
        when(songCommentMapper.selectById(55L)).thenReturn(deleted);
        assertThatThrownBy(() -> service.submitReport(
                new ContentReportCreateDTO(ContentReportTargetType.COMMENT, 55L, "违规")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        // 歌词举报校验所属歌曲存在
        when(songMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.submitReport(
                new ContentReportCreateDTO(ContentReportTargetType.LYRIC, 404L, "错别字")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");
    }

    @Test
    void ownHistoryFiltersCountAndRowsAndIncludesProcessingResult() {
        ContentReport handled = report(1L, USER_ID, ContentReportTargetType.SONG, 10L, ContentReportStatus.RESOLVED);
        handled.setHandleRemark("已经处理");
        handled.setTargetEvidence("原始证据");
        when(contentReportMapper.selectCount(any())).thenAnswer(call -> {
            assertReporterFilter(call.getArgument(0));
            return 1L;
        });
        when(contentReportMapper.selectList(any())).thenAnswer(call -> {
            assertReporterFilter(call.getArgument(0));
            return List.of(handled);
        });
        var page = service.listMyReports(1, 20);
        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getStatus()).isEqualTo(ContentReportStatus.RESOLVED);
            assertThat(item.getHandleRemark()).isEqualTo("已经处理");
            assertThat(item.getTargetSummary()).isEqualTo("原始证据");
        });
    }

    @Test
    void lyricReportCapturesPublishedLyricsAndHidesOfflineSongs() {
        Song published = song(10L, SongPublishStatus.ONLINE);
        when(songMapper.selectById(10L)).thenReturn(published, song(10L, SongPublishStatus.OFFLINE));
        when(lyricService.getLyricBySongId(10L)).thenReturn(new LyricVO(10L, "[00:01.00]原歌词"));
        when(contentReportMapper.insert(any(ContentReport.class))).thenAnswer(call -> {
            ContentReport report = call.getArgument(0);
            assertThat(report.getTargetEvidence()).contains("《测试歌》", "[00:01.00]原歌词");
            return 1;
        });
        var request = new ContentReportCreateDTO(ContentReportTargetType.LYRIC, 10L, "内容问题");
        assertThat(service.submitReport(request).getStatus()).isEqualTo(ContentReportStatus.PENDING);
        assertThatThrownBy(() -> service.submitReport(request)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("不可访问");
        verify(lyricService).getLyricBySongId(10L);
    }

    private static void assertReporterFilter(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ContentReport> query) {
        assertThat(query.getSqlSegment()).contains("reporter_id");
        assertThat(query.getParamNameValuePairs()).containsValue(USER_ID);
    }

    @Test
    void listReportsBatchEnrichesReporterAndTargetSummaries() {
        ContentReport songReport = report(1L, USER_ID, ContentReportTargetType.SONG, 10L, ContentReportStatus.PENDING);
        ContentReport commentReport = report(2L, USER_ID, ContentReportTargetType.COMMENT, 20L, ContentReportStatus.PENDING);

        User reporter = new User();
        reporter.setId(USER_ID);
        reporter.setUsername("bob");
        reporter.setNickname("Bob");

        SongComment comment = new SongComment();
        comment.setId(20L);
        comment.setContent("不当言论");

        when(contentReportMapper.selectCount(any())).thenReturn(2L);
        when(contentReportMapper.selectList(any())).thenReturn(List.of(songReport, commentReport));
        when(userMapper.selectBatchIds(Set.of(USER_ID))).thenReturn(List.of(reporter));
        when(songMapper.selectBatchIds(Set.of(10L))).thenReturn(List.of(song(10L, SongPublishStatus.ONLINE)));
        when(songCommentMapper.selectBatchIds(Set.of(20L))).thenReturn(List.of(comment));

        var page = service.listReports(ContentReportStatus.PENDING, null, 1, 20);

        assertThat(page.getTotal()).isEqualTo(2L);
        assertThat(page.getItems().get(0).getReporterUsername()).isEqualTo("bob");
        assertThat(page.getItems().get(0).getTargetSummary()).isEqualTo("《测试歌》 - 歌手A");
        assertThat(page.getItems().get(0).getTargetSongPublishStatus()).isEqualTo(SongPublishStatus.ONLINE);
        assertThat(page.getItems().get(1).getTargetSummary()).isEqualTo("不当言论");
        assertThat(page.getItems().get(1).getTargetSongPublishStatus()).isNull();
    }

    @Test
    void handleSongReportWithOfflineFlagTakesSongOffline() {
        loginAs(ADMIN_ID, UserRole.ADMIN);
        ContentReport pending = report(1L, USER_ID, ContentReportTargetType.SONG, 10L, ContentReportStatus.PENDING);
        when(contentReportMapper.selectById(1L)).thenReturn(pending, (ContentReport) null);
        when(contentReportMapper.update(isNull(), any())).thenReturn(1);
        when(songMapper.selectByIdForUpdate(10L)).thenReturn(song(10L, SongPublishStatus.ONLINE));
        when(songMapper.update(isNull(), any())).thenReturn(1);
        when(userMapper.selectBatchIds(Set.of(USER_ID, ADMIN_ID))).thenReturn(List.of());
        Song bannedSong = song(10L, SongPublishStatus.OFFLINE);
        bannedSong.setModerationStatus(SongModerationStatus.BANNED);
        when(songMapper.selectBatchIds(Set.of(10L))).thenReturn(List.of(bannedSong));

        var vo = service.handleReport(1L, new AdminReportHandleDTO(ContentReportStatus.RESOLVED, "侵权下架", true));

        assertThat(vo.getStatus()).isEqualTo(ContentReportStatus.RESOLVED);
        assertThat(vo.getHandlerId()).isEqualTo(ADMIN_ID);
        assertThat(vo.getHandleRemark()).isEqualTo("侵权下架");
        assertThat(vo.getTargetSongPublishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(vo.getTargetSongModerationStatus()).isEqualTo(SongModerationStatus.BANNED);
        verify(songMapper).update(isNull(), any());
        verify(auditLogService).record(eq(ADMIN_ID), any(), eq(AuditTargetType.CONTENT_REPORT), eq(1L),
                eq(AuditAction.REPORT_RESOLVE), any(), any(), eq("侵权下架"));
        verify(auditLogService).record(eq(ADMIN_ID), any(), eq(AuditTargetType.SONG), eq(10L),
                eq(AuditAction.SONG_BAN), any(), any(), eq("侵权下架"));
    }

    @Test
    void handleReportRejectsInvalidStatusOfflineCombinationOrAlreadyHandled() {
        loginAs(ADMIN_ID, UserRole.ADMIN);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.handleReport(1L, new AdminReportHandleDTO(ContentReportStatus.PENDING, null, false)));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.handleReport(1L, new AdminReportHandleDTO(ContentReportStatus.DISMISSED, null, true)));

        ContentReport commentReport = report(2L, USER_ID, ContentReportTargetType.COMMENT, 20L, ContentReportStatus.PENDING);
        when(contentReportMapper.selectById(2L)).thenReturn(commentReport);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.handleReport(2L, new AdminReportHandleDTO(ContentReportStatus.RESOLVED, null, true)))
                .withMessageContaining("歌曲");

        ContentReport handled = report(3L, USER_ID, ContentReportTargetType.SONG, 10L, ContentReportStatus.RESOLVED);
        when(contentReportMapper.selectById(3L)).thenReturn(handled);
        assertThatThrownBy(() -> service.handleReport(3L, new AdminReportHandleDTO(ContentReportStatus.DISMISSED, null, false)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已处理");

        verify(songMapper, never()).update(isNull(), any());
    }

    private static void loginAs(Long userId, UserRole role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                userId, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    private static Song song(Long id, SongPublishStatus publishStatus) {
        Song s = new Song();
        s.setId(id);
        s.setName("测试歌");
        s.setArtist("歌手A");
        s.setAuditStatus(SongAuditStatus.APPROVED);
        s.setModerationStatus(SongModerationStatus.NORMAL);
        s.setPublishStatus(publishStatus);
        return s;
    }

    private static ContentReport report(Long id, Long reporterId, ContentReportTargetType type,
                                        Long targetId, ContentReportStatus status) {
        ContentReport r = new ContentReport();
        r.setId(id);
        r.setReporterId(reporterId);
        r.setTargetType(type);
        r.setTargetId(targetId);
        r.setReason("违规内容");
        r.setStatus(status);
        return r;
    }
}
