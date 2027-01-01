package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.dto.AdminLyricApproveDTO;
import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.LyricJobStageMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.AdminLyricReviewService;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.utils.LrcUtil;
import com.example.firstspringboot.vo.AdminFailedLyricVO;
import com.example.firstspringboot.vo.AdminLyricReviewVO;
import com.example.firstspringboot.vo.LyricFailureCountVO;
import com.example.firstspringboot.vo.LyricJobStageVO;
import com.example.firstspringboot.vo.LyricVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理员异常歌词人工复核服务。
 */
@Service("adminLyricReviewService")
@NoArgsConstructor
@AllArgsConstructor
public class AdminLyricReviewServiceImpl implements AdminLyricReviewService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final double MAX_ABS_OFFSET_SECONDS = 300.0;

    @Resource
    private SongLyricJobMapper songLyricJobMapper;

    @Resource
    private LyricJobStageMapper lyricJobStageMapper;

    @Resource
    private SongLyricMapper songLyricMapper;

    @Resource
    private SongMapper songMapper;

    @Resource
    private LyricAudioService lyricAudioService;

    @Resource
    private AudioPreviewUrlResolver audioPreviewUrlResolver;

    @Resource
    private LyricEditorialService lyricEditorialService;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Override
    public List<LyricJobStageVO> latestStages(long jobId) {
        return lyricJobStageMapper.latestStages(jobId);
    }

    @Override
    public List<LyricFailureCountVO> countFailures(int hours) {
        return lyricJobStageMapper.countFailures(hours);
    }

    @Override
    public PageVO<AdminLyricReviewVO> listReviewQueue(int page, int pageSize) {
        validatePage(page, pageSize);

        long total = songLyricJobMapper.countLatestReviewJobs();
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<SongLyricJob> jobs = songLyricJobMapper.findLatestReviewJobs(offset, pageSize);
        if (jobs.isEmpty()) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<Long> songIds = jobs.stream()
                .map(SongLyricJob::getSongId)
                .distinct()
                .toList();

        Map<Long, Song> songs = songsById(songIds);
        Map<Long, SongLyric> lyrics = songLyricMapper.selectBatchIds(songIds).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(SongLyric::getSongId, Function.identity(), (a, b) -> a));

        List<AdminLyricReviewVO> items = jobs.stream().map(job -> {
            Song song = songs.get(job.getSongId());
            SongLyric storedLyric = lyrics.get(job.getSongId());
            String lrcContent = StringUtils.hasText(job.getLrcContent())
                    ? job.getLrcContent()
                    : (storedLyric == null ? null : storedLyric.getLrcContent());
            String referenceText = StringUtils.hasText(job.getReferenceText())
                    ? job.getReferenceText()
                    : (storedLyric == null ? null : storedLyric.getRawContent());
            double lyricOffset = storedLyric != null && storedLyric.getLyricOffset() != null
                    ? storedLyric.getLyricOffset() : 0.0;
            String previewUrl = song == null ? null : audioPreviewUrlResolver.resolve(song.getId(), song.getUrl());
            AdminLyricReviewVO vo = new AdminLyricReviewVO();
            vo.setJobId(job.getId());
            vo.setSongId(job.getSongId());
            vo.setSongName(song == null ? null : song.getName());
            vo.setArtist(song == null ? null : song.getArtist());
            vo.setCover(song == null ? null : song.getCover());
            vo.setPreviewUrl(previewUrl);
            vo.setAudioVersion(job.getAudioVersion());
            vo.setStatus(job.getStatus());
            vo.setAttempts(job.getAttempts());
            vo.setReferenceText(referenceText);
            vo.setLrcContent(lrcContent);
            vo.setLyricOffset(lyricOffset);
            vo.setBaseRevision(reviewRevision(job, storedLyric));
            return vo;
        }).toList();

        return new PageVO<>(page, pageSize, total, items);
    }

    @Override
    public PageVO<AdminFailedLyricVO> listFailedQueue(int page, int pageSize) {
        validatePage(page, pageSize);
        long total = songLyricJobMapper.countLatestFailedJobs();
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }
        List<SongLyricJob> jobs = songLyricJobMapper.findLatestFailedJobs(offset, pageSize);
        Map<Long, Song> songs = songsById(jobs.stream().map(SongLyricJob::getSongId).distinct().toList());
        List<AdminFailedLyricVO> items = jobs.stream().map(job -> {
            Song song = songs.get(job.getSongId());
            return new AdminFailedLyricVO(job.getId(), job.getSongId(), song == null ? null : song.getName(),
                    song == null ? null : song.getArtist(), job.getAttempts(), describeFailure(job.getFailureReason()));
        }).toList();
        return new PageVO<>(page, pageSize, total, items);
    }

    @Transactional
    @Override
    public void retryFailedJob(Long jobId) {
        SongLyricJob job = requireFailedJob(jobId);
        AudioVersionDTO audio = lyricAudioService.resolve(job.getSongId());
        if (audio == null || !audio.getVersion().equals(job.getAudioVersion())) {
            throw new BusinessException("音频缺失或版本已变化，请确认当前音频后重新生成歌词");
        }
        requireTransition(songLyricJobMapper.retryLatestFailedJob(jobId));
    }

    @Transactional
    @Override
    public void transferFailedJob(Long jobId) {
        requireFailedJob(jobId);
        requireTransition(songLyricJobMapper.transferLatestFailedJob(jobId));
    }

    private SongLyricJob requireFailedJob(Long jobId) {
        if (jobId == null || jobId <= 0) {
            throw new IllegalArgumentException("任务编号必须大于0");
        }
        SongLyricJob job = songLyricJobMapper.findById(jobId);
        if (job == null || !"failed".equals(job.getStatus())) {
            throw new BusinessException("歌词任务不在失败队列，请刷新");
        }
        if (songMapper.selectByIdForUpdate(job.getSongId()) == null) {
            throw new BusinessException("歌曲不存在");
        }
        return job;
    }

    private static void requireTransition(int updated) {
        if (updated != 1) {
            throw new BusinessException("歌词任务已变化，请刷新");
        }
    }

    private static String describeFailure(String reason) {
        return switch (reason == null ? "" : reason) {
            case "AUDIO_UNAVAILABLE" -> "音源无法读取，请检查音频存储后重试";
            case "AUDIO_CHANGED" -> "音频版本已变化，请对当前音频重新生成";
            case "WORKER_TIMEOUT" -> "歌词识别超时，请检查任务耗时后重试或转人工";
            case "WORKER_EXIT" -> "歌词识别进程异常退出，请检查模型、依赖和服务日志";
            case "LEASE_EXPIRED" -> "处理租约超时且已达重试上限，可重试或转人工";
            case "WORKER_ERROR" -> "歌词任务处理异常，请检查服务日志后重试";
            default -> "历史任务未记录失败原因，请查看服务日志或转人工";
        };
    }

    private void validatePage(int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }
    }

    private Map<Long, Song> songsById(List<Long> songIds) {
        return songIds.isEmpty()
                ? Map.of()
                : songMapper.selectBatchIds(songIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(Song::getId, Function.identity(), (a, b) -> a));
    }

    @Transactional
    @Override
    public LyricVO approve(Long songId, AdminLyricApproveDTO request) {
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (request != null && request.getLyricOffset() != null) {
            double reqOffset = request.getLyricOffset();
            if (!Double.isFinite(reqOffset) || Math.abs(reqOffset) > MAX_ABS_OFFSET_SECONDS) {
                throw new IllegalArgumentException("歌词偏移量须在 -300 到 300 秒之间");
            }
        }

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }

        SongLyricJob job = songLyricJobMapper.findLatestBySongId(songId);
        if (job == null || !LyricConstants.REVIEW.equals(job.getStatus())) {
            throw new BusinessException("该歌曲当前没有待人工复核的歌词任务");
        }
        AudioVersionDTO currentAudio = lyricAudioService.resolve(songId);
        if (currentAudio != null && !Objects.equals(currentAudio.getVersion(), job.getAudioVersion())) {
            throw new BusinessException("音频版本已变化，请刷新复核队列后重试");
        }

        SongLyric existing = songLyricMapper.selectById(songId);
        if (request != null && (request.getJobId() != null || request.getBaseRevision() != null)
                && (!Objects.equals(request.getJobId(), job.getId())
                    || !Objects.equals(request.getBaseRevision(), reviewRevision(job, existing)))) {
            throw new BusinessException("歌词草稿或已发布版本发生变化，请重新加载复核队列");
        }
        String finalLrc = resolveFinalLrc(request, job, existing);
        if (!LrcUtil.hasTimingsForAllLines(finalLrc)) {
            throw new IllegalArgumentException("歌词每行须包含有效的 LRC 时间戳");
        }
        String rawContent = LrcUtil.stripToRaw(finalLrc);
        if (rawContent.isBlank()) {
            throw new IllegalArgumentException("歌词正文不能为空");
        }

        double offset = request != null && request.getLyricOffset() != null
                ? request.getLyricOffset()
                : (existing != null && existing.getLyricOffset() != null ? existing.getLyricOffset() : 0.0);

        lyricEditorialService.publishApprovedDraft(song, existing, finalLrc, offset);
        int updated = songLyricJobMapper.approveReviewJob(job.getId(), finalLrc, rawContent);
        if (updated != 1) {
            throw new BusinessException("该歌词复核任务状态已变化，请刷新后重试");
        }

        if (auditLogService != null) {
            Long operatorId = LoginUserContext.getUserId();
            if (operatorId != null) {
                auditLogService.record(
                        operatorId,
                        auditLogService.resolveCurrentOperatorRole(),
                        AuditTargetType.LYRIC,
                        songId,
                        AuditAction.LYRIC_APPROVE,
                        "status=" + job.getStatus(),
                        "status=" + LyricConstants.READY,
                        "管理员复核发布歌词"
                );
            }
        }
        return new LyricVO(songId, finalLrc, offset, LyricConstants.READY);
    }

    private String resolveFinalLrc(AdminLyricApproveDTO request, SongLyricJob job, SongLyric existing) {
        if (request != null && StringUtils.hasText(request.getLrcContent())) {
            return request.getLrcContent().strip();
        }
        if (StringUtils.hasText(job.getLrcContent())) {
            return job.getLrcContent().strip();
        }
        if (existing != null && StringUtils.hasText(existing.getLrcContent())) {
            return existing.getLrcContent().strip();
        }
        throw new IllegalArgumentException("歌词内容不能为空");
    }

    static String reviewRevision(SongLyricJob job, SongLyric existing) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            Object[] values = {job.getId(), job.getAudioVersion(), job.getAttempts(),
                    job.getLrcContent(), job.getReferenceText(),
                    existing == null ? null : existing.getLrcContent(),
                    existing == null ? null : existing.getRawContent(),
                    existing == null ? null : existing.getSource(),
                    existing == null ? null : existing.getLyricOffset(),
                    existing == null ? null : existing.getUpdateTime()};
            for (Object value : values) {
                String text = value == null ? null : value.toString();
                byte[] bytes = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
                digest.update((text == null ? "-1:" : bytes.length + ":").getBytes(StandardCharsets.UTF_8));
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("无法计算歌词复核版本", e);
        }
    }

}
