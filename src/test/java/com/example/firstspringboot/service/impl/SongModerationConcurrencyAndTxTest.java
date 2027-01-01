package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.AdminSongAuditService;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.ContentReportService;
import org.springframework.test.util.ReflectionTestUtils;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.service.StorageService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.AdminReportHandleDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.entity.AuditLog;
import com.example.firstspringboot.entity.ContentReport;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.AuditLogMapper;
import com.example.firstspringboot.mapper.ContentReportMapper;
import com.example.firstspringboot.mapper.SongCommentMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 2.4 验收测试：
 * 1. 并发执行作者上架与管理员封禁（两种先后顺序），最终状态恒为 BANNED 且 OFFLINE。
 * 2. 举报处理事务中模拟审计日志或歌曲更新失败，验证事务完整回滚。
 */
@ExtendWith(MockitoExtension.class)
class SongModerationConcurrencyAndTxTest {

    private static final long CREATOR_ID = 42L;
    private static final long ADMIN_ID = 1L;
    private static final long SONG_ID = 100L;

    @Mock
    private SongMapper songMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ContentReportMapper contentReportMapper;
    @Mock
    private SongCommentMapper songCommentMapper;
    @Mock
    private AuditLogMapper auditLogMapper;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private ObjectProvider<StorageService> storageServiceProvider;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "moderation-conc-test");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, AuditLog.class);
        TableInfoHelper.initTableInfo(assistant, ContentReport.class);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void concurrentCreatorPublishAndAdminBanAlwaysEndsBannedAndOffline() throws Exception {
        // 两种交错顺序均验证：先封禁后上架、先上架后封禁
        runRace(true);
        runRace(false);
    }

    @SuppressWarnings("unchecked")
    private void runRace(boolean banWinsFirst) throws Exception {
        Song state = new Song();
        state.setId(SONG_ID);
        state.setName("并发测试歌");
        state.setCreatorId(CREATOR_ID);
        state.setAuditStatus(SongAuditStatus.APPROVED);
        state.setPublishStatus(SongPublishStatus.OFFLINE);
        state.setModerationStatus(SongModerationStatus.NORMAL);

        Object lock = new Object();
        CountDownLatch firstCommitted = new CountDownLatch(1);
        AtomicReference<Throwable> creatorError = new AtomicReference<>();
        AtomicReference<Throwable> adminError = new AtomicReference<>();
        AtomicReference<String> banBeforeState = new AtomicReference<>();

        SongMapper raceSongMapper = mock(SongMapper.class);
        AuditLogMapper raceAuditMapper = mock(AuditLogMapper.class);
        SongLyricJobMapper raceJobMapper = mock(SongLyricJobMapper.class);
        when(raceAuditMapper.insert(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog log = inv.getArgument(0);
            if ("SONG_BAN".equals(log.getAction())) {
                banBeforeState.set(log.getBeforeState());
            }
            return 1;
        });
        when(raceSongMapper.selectById(SONG_ID)).thenAnswer(inv -> copy(state));
        when(raceSongMapper.selectByIdForUpdate(SONG_ID)).thenAnswer(inv -> copy(state));
        when(raceSongMapper.update(isNull(), any())).thenAnswer(inv -> {
            LambdaUpdateWrapper<Song> wrapper = inv.getArgument(1);
            return applyConditionalSongUpdate(state, wrapper);
        });

        AuditLogService auditLogService = new AuditLogServiceImpl(raceAuditMapper);
        CreatorSongServiceImpl creatorService = new CreatorSongServiceImpl();
        ReflectionTestUtils.setField(creatorService, "songMapper", raceSongMapper);
        ReflectionTestUtils.setField(creatorService, "songLyricJobMapper", raceJobMapper);
        ReflectionTestUtils.setField(creatorService, "auditLogService", auditLogService);
        AdminSongAuditService adminService = new AdminSongAuditServiceImpl(
                raceSongMapper, userMapper, new AudioPreviewUrlResolver(storageServiceProvider), auditLogService);

        var executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> creatorFuture = executor.submit(() -> {
                try {
                    loginAs(CREATOR_ID, UserRole.CREATOR);
                    if (banWinsFirst) {
                        assertThat(firstCommitted.await(5, TimeUnit.SECONDS)).isTrue();
                    }
                    synchronized (lock) {
                        creatorService.updatePublishStatus(SONG_ID, new CreatorSongStatusDTO(SongPublishStatus.ONLINE));
                    }
                } catch (Throwable t) {
                    creatorError.set(t);
                } finally {
                    if (!banWinsFirst) {
                        firstCommitted.countDown();
                    }
                    SecurityContextHolder.clearContext();
                }
            });
            Future<?> adminFuture = executor.submit(() -> {
                try {
                    loginAs(ADMIN_ID, UserRole.ADMIN);
                    if (!banWinsFirst) {
                        assertThat(firstCommitted.await(5, TimeUnit.SECONDS)).isTrue();
                    }
                    synchronized (lock) {
                        adminService.banSong(SONG_ID, new AdminSongBanDTO("违规封禁"));
                    }
                } catch (Throwable t) {
                    adminError.set(t);
                } finally {
                    if (banWinsFirst) {
                        firstCommitted.countDown();
                    }
                    SecurityContextHolder.clearContext();
                }
            });
            creatorFuture.get(10, TimeUnit.SECONDS);
            adminFuture.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        // 无论谁先提交，管理员封禁必然成功，最终状态恒为 BANNED + OFFLINE
        assertThat(adminError.get()).isNull();
        assertThat(state.getModerationStatus()).isEqualTo(SongModerationStatus.BANNED);
        assertThat(state.getPublishStatus()).isEqualTo(SongPublishStatus.OFFLINE);
        assertThat(banBeforeState.get()).contains(banWinsFirst ? "publish=OFFLINE" : "publish=ONLINE");
        if (banWinsFirst) {
            assertThat(creatorError.get()).isInstanceOf(BusinessException.class);
        } else {
            assertThat(creatorError.get()).isNull();
        }
    }

    @Test
    void handleReportRollsBackWhenAuditLogWriteFails() {
        SimpleTransactionStatus txStatus = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any())).thenReturn(txStatus);

        ContentReport pending = new ContentReport();
        pending.setId(50L);
        pending.setReporterId(7L);
        pending.setTargetType(ContentReportTargetType.SONG);
        pending.setTargetId(SONG_ID);
        pending.setReason("涉嫌侵权");
        pending.setStatus(ContentReportStatus.PENDING);

        Song online = new Song();
        online.setId(SONG_ID);
        online.setName("侵权测试");
        online.setAuditStatus(SongAuditStatus.APPROVED);
        online.setPublishStatus(SongPublishStatus.ONLINE);
        online.setModerationStatus(SongModerationStatus.NORMAL);

        when(contentReportMapper.selectById(50L)).thenReturn(pending);
        when(contentReportMapper.update(isNull(), any())).thenReturn(1);
        when(songMapper.selectByIdForUpdate(SONG_ID)).thenReturn(online);
        when(songMapper.update(isNull(), any())).thenReturn(1);
        // 第一次写举报审计成功，第二次写歌曲封禁审计失败 -> 整个事务回滚
        when(auditLogMapper.insert(any(AuditLog.class)))
                .thenReturn(1)
                .thenThrow(new DataAccessResourceFailureException("audit_log write failed"));

        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TxConfig.class);
            ctx.registerBean(PlatformTransactionManager.class, () -> transactionManager);
            ctx.registerBean(ContentReportMapper.class, () -> contentReportMapper);
            ctx.registerBean(SongMapper.class, () -> songMapper);
            ctx.registerBean(SongCommentMapper.class, () -> songCommentMapper);
            ctx.registerBean(LyricService.class, () -> mock(LyricService.class));
            ctx.registerBean(UserMapper.class, () -> userMapper);
            ctx.registerBean(AuditLogMapper.class, () -> auditLogMapper);
            ctx.registerBean(AuditLogServiceImpl.class);
            ctx.registerBean(ContentReportServiceImpl.class);
            ctx.refresh();

            loginAs(ADMIN_ID, UserRole.ADMIN);
            ContentReportService service = ctx.getBean(ContentReportService.class);

            assertThatThrownBy(() -> service.handleReport(50L,
                    new AdminReportHandleDTO(ContentReportStatus.RESOLVED, "侵权封禁", true)))
                    .isInstanceOf(DataAccessResourceFailureException.class);

            verify(transactionManager).rollback(txStatus);
            verify(transactionManager, never()).commit(any());
        }
    }

    private static int applyConditionalSongUpdate(Song state, LambdaUpdateWrapper<Song> wrapper) {
        String sqlSet = wrapper.getSqlSet();
        String sqlWhere = wrapper.getSqlSegment();
        Map<String, Object> params = wrapper.getParamNameValuePairs();
        if (sqlWhere.contains("moderation_status") && params.containsValue(SongModerationStatus.NORMAL)
                && state.getModerationStatus() != SongModerationStatus.NORMAL) {
            return 0;
        }
        if (sqlSet.contains("moderation_status")) {
            state.setModerationStatus(SongModerationStatus.BANNED);
            state.setPublishStatus(SongPublishStatus.OFFLINE);
            state.setBanReason("违规封禁");
            state.setBannedAt(LocalDateTime.now());
            state.setBannedBy(ADMIN_ID);
            return 1;
        }
        if (sqlSet.contains("publish_status")) {
            state.setPublishStatus(SongPublishStatus.ONLINE);
            return 1;
        }
        return 0;
    }

    private static Song copy(Song s) {
        Song c = new Song();
        c.setId(s.getId());
        c.setName(s.getName());
        c.setCreatorId(s.getCreatorId());
        c.setAuditStatus(s.getAuditStatus());
        c.setPublishStatus(s.getPublishStatus());
        c.setModerationStatus(s.getModerationStatus());
        c.setBanReason(s.getBanReason());
        c.setBannedAt(s.getBannedAt());
        c.setBannedBy(s.getBannedBy());
        return c;
    }

    private static void loginAs(long userId, UserRole role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                userId, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TxConfig {
    }
}
