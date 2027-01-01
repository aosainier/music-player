package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.utils.SongVisibilityUtil;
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
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.ContentReportMapper;
import com.example.firstspringboot.mapper.SongCommentMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.ContentReportService;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.vo.AdminReportVO;
import com.example.firstspringboot.vo.ContentReportVO;
import com.example.firstspringboot.vo.LyricVO;
import com.example.firstspringboot.vo.MyReportVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 用户内容举报与管理员处理服务。
 */
@Service("contentReportService")
@NoArgsConstructor
@AllArgsConstructor
public class ContentReportServiceImpl implements ContentReportService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_REASON_LENGTH = 1000;
    private static final int MAX_EVIDENCE_LENGTH = 16000;

    @Resource
    private ContentReportMapper contentReportMapper;

    @Resource
    private SongMapper songMapper;

    @Resource
    private SongCommentMapper songCommentMapper;

    @Resource
    private LyricService lyricService;

    @Resource
    private UserMapper userMapper;

    @Resource
    private AuditLogService auditLogService;

    @Transactional
    @Override
    public ContentReportVO submitReport(ContentReportCreateDTO request) {
        Long reporterId = LoginUserContext.requireLoginId("请先登录");
        if (request == null || request.getTargetType() == null) {
            throw new IllegalArgumentException("举报目标类型不能为空");
        }
        if (request.getTargetId() == null || request.getTargetId() <= 0) {
            throw new IllegalArgumentException("举报目标ID须大于0");
        }
        String reason = request.getReason() == null ? "" : request.getReason().strip();
        if (reason.isEmpty() || reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("举报原因须在1至1000个字符之间");
        }

        String evidence = captureEvidence(request.getTargetType(), request.getTargetId());

        boolean duplicated = contentReportMapper.exists(new LambdaQueryWrapper<ContentReport>()
                .eq(ContentReport::getReporterId, reporterId)
                .eq(ContentReport::getTargetType, request.getTargetType())
                .eq(ContentReport::getTargetId, request.getTargetId())
                .eq(ContentReport::getStatus, ContentReportStatus.PENDING));
        if (duplicated) {
            throw new BusinessException("您已举报过该内容，请等待管理员处理");
        }

        ContentReport report = new ContentReport();
        report.setReporterId(reporterId);
        report.setTargetType(request.getTargetType());
        report.setTargetId(request.getTargetId());
        report.setReason(reason);
        report.setTargetEvidence(evidence);
        report.setStatus(ContentReportStatus.PENDING);

        if (contentReportMapper.insert(report) != 1) {
            throw new BusinessException("提交举报失败，请稍后重试");
        }

        ContentReport saved = report.getId() != null ? contentReportMapper.selectById(report.getId()) : null;
        return ContentReportVO.from(saved != null ? saved : report);
    }

    @Override
    public PageVO<MyReportVO> listMyReports(int page, int pageSize) {
        Long reporterId = LoginUserContext.requireLoginId("请先登录");
        validatePage(page, pageSize);
        long offset = (long) (page - 1) * pageSize;
        long total = contentReportMapper.selectCount(new LambdaQueryWrapper<ContentReport>()
                .eq(ContentReport::getReporterId, reporterId));
        if (offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }
        var items = contentReportMapper.selectList(new LambdaQueryWrapper<ContentReport>()
                .eq(ContentReport::getReporterId, reporterId)
                .orderByDesc(ContentReport::getCreatedAt, ContentReport::getId)
                .last("LIMIT " + offset + ", " + pageSize))
                .stream().map(report -> new MyReportVO(report.getId(), report.getTargetType(),
                        report.getTargetId(), report.getReason(), report.getStatus(), report.getHandleRemark(),
                        report.getCreatedAt(), report.getUpdatedAt(), excerpt(report.getTargetEvidence(), 200)))
                .toList();
        return new PageVO<>(page, pageSize, total, items);
    }

    private static void validatePage(int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }
    }

    @Override
    public PageVO<AdminReportVO> listReports(ContentReportStatus status, ContentReportTargetType targetType,
                                         int page, int pageSize) {
        validatePage(page, pageSize);
        LambdaQueryWrapper<ContentReport> countQuery = buildFilterQuery(status, targetType);
        long total = contentReportMapper.selectCount(countQuery);
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<ContentReport> reports = contentReportMapper.selectList(
                buildFilterQuery(status, targetType)
                        .orderByDesc(ContentReport::getCreatedAt, ContentReport::getId)
                        .last("LIMIT " + offset + ", " + pageSize));
        return new PageVO<>(page, pageSize, total, enrichReports(reports));
    }

    @Transactional
    @Override
    public AdminReportVO handleReport(Long reportId, AdminReportHandleDTO request) {
        Long handlerId = LoginUserContext.requireLoginId("请先登录");
        if (reportId == null || reportId <= 0) {
            throw new IllegalArgumentException("举报ID必须大于0");
        }
        if (request == null || (request.getStatus() != ContentReportStatus.RESOLVED
                && request.getStatus() != ContentReportStatus.DISMISSED)) {
            throw new IllegalArgumentException("处理状态须为 RESOLVED 或 DISMISSED");
        }

        boolean takeSongOffline = Boolean.TRUE.equals(request.getOfflineSong());
        if (takeSongOffline && request.getStatus() != ContentReportStatus.RESOLVED) {
            throw new IllegalArgumentException("仅标记已处理时才可执行下架处理");
        }

        ContentReport report = contentReportMapper.selectById(reportId);
        if (report == null) {
            throw new BusinessException("举报记录不存在");
        }
        if (report.getStatus() != ContentReportStatus.PENDING) {
            throw new BusinessException("该举报已处理，请刷新后查看");
        }
        if (takeSongOffline && report.getTargetType() != ContentReportTargetType.SONG) {
            throw new IllegalArgumentException("仅举报对象为歌曲时支持下架处理");
        }

        String remark = StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null;
        int updated = contentReportMapper.update(null, new LambdaUpdateWrapper<ContentReport>()
                .eq(ContentReport::getId, reportId)
                .eq(ContentReport::getStatus, ContentReportStatus.PENDING)
                .set(ContentReport::getStatus, request.getStatus())
                .set(ContentReport::getHandlerId, handlerId)
                .set(ContentReport::getHandleRemark, remark));
        if (updated != 1) {
            throw new BusinessException("该举报已处理，请刷新后查看");
        }

        String operatorRole = auditLogService.resolveCurrentOperatorRole();
        auditLogService.record(
                handlerId,
                operatorRole,
                AuditTargetType.CONTENT_REPORT,
                reportId,
                request.getStatus() == ContentReportStatus.RESOLVED ? AuditAction.REPORT_RESOLVE : AuditAction.REPORT_DISMISS,
                "status=" + ContentReportStatus.PENDING,
                "status=" + request.getStatus(),
                remark
        );

        if (takeSongOffline) {
            Song song = songMapper.selectByIdForUpdate(report.getTargetId());
            if (song == null) {
                throw new BusinessException("被举报的歌曲不存在");
            }
            String banReason = resolveBanReason(remark, report.getReason());
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            int songUpdated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                    .eq(Song::getId, report.getTargetId())
                    .set(Song::getModerationStatus, SongModerationStatus.BANNED)
                    .set(Song::getPublishStatus, SongPublishStatus.OFFLINE)
                    .set(Song::getBanReason, banReason)
                    .set(Song::getBannedAt, now)
                    .set(Song::getBannedBy, handlerId));
            if (songUpdated != 1) {
                throw new BusinessException("封禁违规歌曲失败，请刷新后重试");
            }
            auditLogService.record(
                    handlerId,
                    operatorRole,
                    AuditTargetType.SONG,
                    report.getTargetId(),
                    AuditAction.SONG_BAN,
                    SongVisibilityUtil.stateSnapshot(song),
                    SongVisibilityUtil.stateSnapshot(song.getAuditStatus(), SongPublishStatus.OFFLINE, SongModerationStatus.BANNED),
                    banReason
            );
        }

        ContentReport latest = contentReportMapper.selectById(reportId);
        if (latest == null) {
            report.setStatus(request.getStatus());
            report.setHandlerId(handlerId);
            report.setHandleRemark(remark);
            latest = report;
        }
        return enrichReports(List.of(latest)).get(0);
    }

    private String captureEvidence(ContentReportTargetType targetType, Long targetId) {
        String evidence = switch (targetType) {
            case SONG -> songSummary(requireReportableSong(targetId));
            case COMMENT -> {
                SongComment comment = songCommentMapper.selectById(targetId);
                if (comment == null || SongComment.DELETED_CONTENT.equals(comment.getContent())) {
                    throw new BusinessException("被举报的评论不存在");
                }
                requireReportableSong(comment.getSongId());
                yield comment.getContent();
            }
            case LYRIC -> {
                Song song = requireReportableSong(targetId);
                LyricVO lyric = lyricService.getLyricBySongId(targetId);
                if (lyric == null || !StringUtils.hasText(lyric.getLrc())) {
                    throw new BusinessException("被举报的歌词不存在");
                }
                yield songSummary(song) + "\n" + lyric.getLrc();
            }
        };
        return excerpt(evidence, MAX_EVIDENCE_LENGTH);
    }

    private Song requireReportableSong(Long songId) {
        Song song = songMapper.selectById(songId);
        if (!SongVisibilityUtil.isPubliclyVisible(song)) {
            throw new BusinessException("被举报的歌曲不存在或暂不可访问");
        }
        return song;
    }

    private static String songSummary(Song song) {
        return "《" + song.getName() + "》 - " + song.getArtist();
    }

    private static String excerpt(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max;
        return text.substring(0, end);
    }

    private static LambdaQueryWrapper<ContentReport> buildFilterQuery(ContentReportStatus status,
                                                                      ContentReportTargetType targetType) {
        return new LambdaQueryWrapper<ContentReport>()
                .eq(status != null, ContentReport::getStatus, status)
                .eq(targetType != null, ContentReport::getTargetType, targetType);
    }

    private List<AdminReportVO> enrichReports(List<ContentReport> reports) {
        if (reports.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new HashSet<>();
        Set<Long> songIds = new HashSet<>();
        Set<Long> commentIds = new HashSet<>();
        for (ContentReport report : reports) {
            if (report.getReporterId() != null) {
                userIds.add(report.getReporterId());
            }
            if (report.getHandlerId() != null) {
                userIds.add(report.getHandlerId());
            }
            if (report.getTargetId() != null) {
                if (report.getTargetType() == ContentReportTargetType.SONG
                        || report.getTargetType() == ContentReportTargetType.LYRIC) {
                    songIds.add(report.getTargetId());
                } else if (report.getTargetType() == ContentReportTargetType.COMMENT) {
                    commentIds.add(report.getTargetId());
                }
            }
        }

        Map<Long, User> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
        Map<Long, Song> songs = songIds.isEmpty()
                ? Map.of()
                : songMapper.selectBatchIds(songIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(Song::getId, Function.identity(), (a, b) -> a));
        Map<Long, SongComment> comments = commentIds.isEmpty()
                ? Map.of()
                : songCommentMapper.selectBatchIds(commentIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(SongComment::getId, Function.identity(), (a, b) -> a));

        return reports.stream().map(report -> {
            User reporter = users.get(report.getReporterId());
            User handler = users.get(report.getHandlerId());
            String summary = null;
            SongPublishStatus songPublishStatus = null;
            SongModerationStatus songModerationStatus = null;
            if (report.getTargetType() == ContentReportTargetType.SONG
                    || report.getTargetType() == ContentReportTargetType.LYRIC) {
                Song song = songs.get(report.getTargetId());
                if (song != null) {
                    summary = songSummary(song);
                    if (report.getTargetType() == ContentReportTargetType.SONG) {
                        songPublishStatus = song.getPublishStatus();
                        songModerationStatus = song.getModerationStatus();
                    }
                }
            } else if (report.getTargetType() == ContentReportTargetType.COMMENT) {
                SongComment comment = comments.get(report.getTargetId());
                if (comment != null) {
                    summary = comment.getContent();
                }
            }
            AdminReportVO vo = new AdminReportVO();
            vo.setId(report.getId());
            vo.setReporterId(report.getReporterId());
            vo.setReporterUsername(reporter == null ? null : reporter.getUsername());
            vo.setReporterNickname(reporter == null ? null : reporter.getNickname());
            vo.setTargetType(report.getTargetType());
            vo.setTargetId(report.getTargetId());
            vo.setTargetSummary(summary);
            vo.setTargetSongPublishStatus(songPublishStatus);
            vo.setTargetSongModerationStatus(songModerationStatus);
            vo.setReason(report.getReason());
            vo.setStatus(report.getStatus());
            vo.setHandlerId(report.getHandlerId());
            vo.setHandlerUsername(handler == null ? null : handler.getUsername());
            vo.setHandlerNickname(handler == null ? null : handler.getNickname());
            vo.setHandleRemark(report.getHandleRemark());
            vo.setCreatedAt(report.getCreatedAt());
            vo.setUpdatedAt(report.getUpdatedAt());
            vo.setEvidence(report.getTargetEvidence());
            return vo;
        }).toList();
    }

    private static String resolveBanReason(String remark, String reportReason) {
        String raw = StringUtils.hasText(remark)
                ? remark.strip()
                : "举报成立违规封禁：" + (reportReason == null ? "" : reportReason.strip());
        return raw.length() <= MAX_REASON_LENGTH ? raw : raw.substring(0, MAX_REASON_LENGTH);
    }
}
