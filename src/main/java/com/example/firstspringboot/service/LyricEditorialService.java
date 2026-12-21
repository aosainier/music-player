package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.LyricSourceRank;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.dto.LyricEditorialDTO;
import com.example.firstspringboot.entity.LyricCorrection;
import com.example.firstspringboot.entity.LyricVersion;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.LyricCorrectionMapper;
import com.example.firstspringboot.mapper.LyricVersionMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.utils.LrcUtil;
import com.example.firstspringboot.vo.LyricEditorialVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
@Slf4j
@RequiredArgsConstructor
public class LyricEditorialService {

    public static final String EDITOR_ROUTE = "/creator/songs/{songId}/lyric-editor";

    private static final String PENDING = "PENDING";
    private static final String APPLIED = "APPLIED";
    private static final String DISMISSED = "DISMISSED";
    private static final int MAX_LRC_LENGTH = 150_000;
    private static final Pattern TIMED_LINE =
            Pattern.compile("^(\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?])(.*)$");

    private final SongMapper songMapper;
    private final SongLyricMapper lyricMapper;
    private final LyricVersionMapper versionMapper;
    private final LyricCorrectionMapper correctionMapper;
    private final LyricService lyricService;
    private final LyricGenerationService generationService;
    private final LyricAudioService audioService;
    private final LyricCacheService lyricCache;
    private final LegacyAudioService legacyAudioService;
    private final AudioPreviewUrlResolver previewResolver;

    @Transactional
    public LyricEditorialVO.Correction suggest(LyricEditorialDTO.Correction request) {
        Long userId = LoginUserContext.requireLoginId("请先登录后提交歌词纠错");
        Song song = songMapper.selectByIdForUpdate(request.songId());
        if (!SongVisibility.isPubliclyVisible(song)) {
            throw new BusinessException("歌曲不存在或暂不可纠错");
        }
        State current = readState(song.getId());
        String original = validateSingleLine(request.originalText());
        String suggested = validateSingleLine(request.suggestedText());
        if (original.equals(suggested)) {
            throw new IllegalArgumentException("建议歌词与原句相同");
        }
        replaceLine(current.lrc(), request.timestampMs(), original, suggested);
        var duplicate = new LambdaQueryWrapper<LyricCorrection>()
                .eq(LyricCorrection::getSongId, song.getId())
                .eq(LyricCorrection::getReporterId, userId)
                .eq(LyricCorrection::getTimestampMs, request.timestampMs())
                .eq(LyricCorrection::getBaseRevision, current.revision())
                .eq(LyricCorrection::getStatus, PENDING);
        if (correctionMapper.exists(duplicate)) {
            throw new BusinessException("该行已有您提交的待处理纠错");
        }

        var correction = new LyricCorrection();
        correction.setSongId(song.getId());
        correction.setReporterId(userId);
        correction.setTimestampMs(request.timestampMs());
        correction.setOriginalText(original);
        correction.setSuggestedText(suggested);
        correction.setBaseRevision(current.revision());
        correction.setStatus(PENDING);
        correction.setCreatedAt(LocalDateTime.now());
        if (correctionMapper.insert(correction) != 1) {
            throw new BusinessException("歌词纠错保存失败");
        }
        return correctionView(correction);
    }

    @Transactional
    public LyricEditorialVO.Editor editor(Long songId) {
        Song song = requireEditor(songId, false);
        return editorView(song, readState(songId));
    }

    public Optional<Resource> previewLocalAudio(Long songId) {
        Song song = requireEditor(songId, false);
        return legacyAudioService.findPreviewAudio(song.getId());
    }

    @Transactional
    public LyricEditorialVO.Editor save(Long songId, LyricEditorialDTO.Edit request) {
        Song song = requireEditor(songId, true);
        State current = requireRevision(songId, request.revision());
        return editorView(song, publish(songId, current, request.lrcContent(), request.lyricOffset(), "EDIT"));
    }

    public LyricEditorialVO.Page<LyricEditorialVO.Correction> corrections(Long songId, int page, int pageSize) {
        requireEditor(songId, false);
        long offset = pageOffset(page, pageSize);
        var filter = new LambdaQueryWrapper<LyricCorrection>().eq(LyricCorrection::getSongId, songId);
        long total = correctionMapper.selectCount(filter);
        if (offset >= total) {
            return new LyricEditorialVO.Page<>(page, pageSize, total, List.of());
        }
        var rows = correctionMapper.selectList(filter.orderByAsc(LyricCorrection::getStatus)
                .orderByDesc(LyricCorrection::getId).last("LIMIT " + offset + ", " + pageSize));
        return new LyricEditorialVO.Page<>(page, pageSize, total,
                rows.stream().map(LyricEditorialService::correctionView).toList());
    }

    @Transactional
    public LyricEditorialVO.Editor review(Long songId, Long correctionId, LyricEditorialDTO.Review request) {
        Song song = requireEditor(songId, true);
        LyricCorrection correction = correctionMapper.selectById(correctionId);
        if (correction == null || !songId.equals(correction.getSongId()) || !PENDING.equals(correction.getStatus())) {
            throw new BusinessException("该纠错已处理或不存在");
        }
        State current = requireRevision(songId, request.revision());
        State result = current;
        if (request.approve()) {
            // 即使其他行已经修改，也只在本行的时间和原句仍唯一匹配时应用建议。
            String replaced = replaceLine(current.lrc(), correction.getTimestampMs(),
                    correction.getOriginalText(), correction.getSuggestedText());
            result = publish(songId, current, replaced, current.offset(), "CORRECTION");
        }

        int updated = correctionMapper.update(null, new LambdaUpdateWrapper<LyricCorrection>()
                .eq(LyricCorrection::getId, correctionId)
                .eq(LyricCorrection::getSongId, songId)
                .eq(LyricCorrection::getStatus, PENDING)
                .set(LyricCorrection::getStatus, request.approve() ? APPLIED : DISMISSED)
                .set(LyricCorrection::getReviewedBy, LoginUserContext.getUserId())
                .set(LyricCorrection::getReviewedAt, LocalDateTime.now()));
        if (updated != 1) {
            throw new BusinessException("纠错状态已更新，请刷新后重试");
        }
        return editorView(song, result);
    }

    public LyricEditorialVO.Page<LyricEditorialVO.Version> versions(Long songId, int page, int pageSize) {
        requireEditor(songId, false);
        long offset = pageOffset(page, pageSize);
        var filter = new LambdaQueryWrapper<LyricVersion>().eq(LyricVersion::getSongId, songId);
        long total = versionMapper.selectCount(filter);
        if (offset >= total) {
            return new LyricEditorialVO.Page<>(page, pageSize, total, List.of());
        }
        var rows = versionMapper.selectList(filter.orderByDesc(LyricVersion::getId)
                .last("LIMIT " + offset + ", " + pageSize));
        return new LyricEditorialVO.Page<>(page, pageSize, total,
                rows.stream().map(version -> new LyricEditorialVO.Version(
                        version.getId(), version.getAction(), version.getLrcContent(),
                        version.getLyricOffset(), version.getCreatedAt())).toList());
    }

    @Transactional
    public LyricEditorialVO.Editor rollback(Long songId, Long versionId, LyricEditorialDTO.Rollback request) {
        Song song = requireEditor(songId, true);
        State current = requireRevision(songId, request.revision());
        LyricVersion version = versionMapper.selectById(versionId);
        if (version == null || !songId.equals(version.getSongId())) {
            throw new BusinessException("歌词版本不存在");
        }
        return editorView(song, publish(songId, current, version.getLrcContent(), version.getLyricOffset(), "ROLLBACK"));
    }

    /** 管理员审核任务先锁歌曲行，再在同一事务中发布歌词版本。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publishApprovedDraft(Song song, SongLyric existing, String finalLrc, double offset) {
        State current = readState(song.getId(), existing);
        publish(song.getId(), current, finalLrc, offset, "REVIEW");
    }

    private Song requireEditor(Long songId, boolean lock) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        boolean creator = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CREATOR".equals(authority.getAuthority()));
        if (!admin && !creator) {
            throw new AccessDeniedException("无权管理该歌曲的歌词");
        }
        Song song = lock ? songMapper.selectByIdForUpdate(songId) : songMapper.selectById(songId);
        if (song == null || (!admin && !userId.equals(song.getCreatorId()))) {
            throw new AccessDeniedException("无权管理该歌曲的歌词");
        }
        return song;
    }

    private State requireRevision(Long songId, String revision) {
        State current = readState(songId);
        if (!current.revision().equals(revision)) {
            throw new BusinessException("歌词已更新，请重新加载后再编辑");
        }
        return current;
    }

    private State readState(Long songId) {
        return readState(songId, lyricMapper.selectById(songId));
    }

    private State readState(Long songId, SongLyric stored) {
        LyricVersion latest = versionMapper.selectOne(new LambdaQueryWrapper<LyricVersion>()
                .eq(LyricVersion::getSongId, songId).orderByDesc(LyricVersion::getId).last("LIMIT 1"));
        String lrc = stored == null ? null : stored.getLrcContent();
        Double offset = stored == null ? null : stored.getLyricOffset();
        String reference = generationService.trustedReference(stored);
        if (stored == null || !LyricSourceRank.MANUAL.equals(stored.getSource())
                || !LrcUtil.hasTimingsForAllLines(lrc) || !Objects.equals(reference, LrcUtil.stripToRaw(lrc))) {
            var publicLyric = lyricService.getLyricBySongId(songId);
            lrc = publicLyric.getLrc();
            offset = publicLyric.getLyricOffset();
        }
        String normalizedLrc = lrc == null ? "" : lrc.strip();
        double normalizedOffset = offset == null ? 0.0 : offset;
        Long latestId = latest == null ? null : latest.getId();
        boolean versionMatches = latest != null && normalizedLrc.equals(latest.getLrcContent())
                && Double.compare(normalizedOffset, latest.getLyricOffset()) == 0;
        return new State(stored, normalizedLrc, normalizedOffset,
                fingerprint(normalizedLrc, normalizedOffset, latestId), versionMatches);
    }

    private State publish(Long songId, State current, String newLrc, double offset, String action) {
        String lrc = newLrc.strip();
        if (lrc.length() > MAX_LRC_LENGTH || !LrcUtil.hasTimingsForAllLines(lrc)) {
            throw new IllegalArgumentException("歌词每行需要有效的 LRC 时间戳，最多 150000 个字符");
        }
        String raw = LrcUtil.stripToRaw(lrc);
        if (raw.isBlank()) {
            throw new IllegalArgumentException("歌词内容不能为空");
        }
        if (!Double.isFinite(offset) || Math.abs(offset) > 300) {
            throw new IllegalArgumentException("歌词偏移量须在 -300 到 300 秒之间");
        }
        double savedOffset = Math.round(offset * 1000) / 1000.0;
        Long editorId = LoginUserContext.requireLoginId("请先登录");

        if (!current.versionMatches() && LrcUtil.hasTimingsForAllLines(current.lrc())) {
            saveVersion(songId, editorId, current.lrc(), current.offset(), "BASELINE");
        }
        Long versionId = saveVersion(songId, editorId, lrc, savedOffset, action);
        SongLyric lyric = new SongLyric();
        lyric.setSongId(songId);
        lyric.setLrcContent(lrc);
        lyric.setRawContent(raw);
        lyric.setSource(LyricSourceRank.MANUAL);
        lyric.setLyricOffset(savedOffset);
        int saved = current.stored() == null ? lyricMapper.insert(lyric) : lyricMapper.updateById(lyric);
        if (saved != 1) {
            throw new BusinessException("歌词发布失败，请重试");
        }
        evictAfterCommit(songId);
        return new State(lyric, lrc, savedOffset, fingerprint(lrc, savedOffset, versionId), true);
    }

    private Long saveVersion(Long songId, Long editorId, String lrc, double offset, String action) {
        var version = new LyricVersion();
        version.setSongId(songId);
        version.setEditorId(editorId);
        version.setLrcContent(lrc);
        version.setLyricOffset(offset);
        version.setAction(action);
        version.setCreatedAt(LocalDateTime.now());
        if (versionMapper.insert(version) != 1 || version.getId() == null) {
            throw new BusinessException("歌词版本保存失败");
        }
        return version.getId();
    }

    private void evictAfterCommit(Long songId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    var audio = audioService.resolve(songId);
                    if (audio != null) {
                        lyricCache.evict(RedisKeyConstants.PUBLISHED_LYRIC + songId + ":" + audio.version());
                    }
                } catch (RuntimeException e) {
                    log.warn("歌曲 {} 发布后的歌词缓存失效失败", songId, e);
                }
            }
        });
    }

    private LyricEditorialVO.Editor editorView(Song song, State state) {
        String url = LegacyAudioService.isLegacyUrl(song.getUrl())
                ? EDITOR_ROUTE.replace("{songId}", song.getId().toString()) + "/audio"
                : previewResolver.resolve(song.getId(), song.getUrl());
        return new LyricEditorialVO.Editor(song.getId(), song.getName(), url, state.lrc(), state.offset(), state.revision());
    }

    private static LyricEditorialVO.Correction correctionView(LyricCorrection item) {
        return new LyricEditorialVO.Correction(item.getId(), item.getTimestampMs(), item.getOriginalText(),
                item.getSuggestedText(), item.getStatus(), item.getCreatedAt(), item.getReviewedAt());
    }

    private static long pageOffset(int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("页码必须为正数，每页数量须在 1 至 100 之间");
        }
        return (long) (page - 1) * pageSize;
    }

    private static String validateSingleLine(String value) {
        String line = value.strip();
        if (line.isBlank() || line.lines().count() != 1 || line.contains("\n") || line.contains("\r")) {
            throw new IllegalArgumentException("纠错须提交单行歌词");
        }
        return line;
    }

    static String replaceLine(String lrc, long timestampMs, String original, String suggestion) {
        List<String> lines = new ArrayList<>(lrc.lines().toList());
        int match = -1;
        String tag = null;
        for (int i = 0; i < lines.size(); i++) {
            var parsed = TIMED_LINE.matcher(lines.get(i).strip());
            if (!parsed.matches() || !parsed.group(5).strip().equals(original)) {
                continue;
            }
            long minutes = Long.parseLong(parsed.group(2));
            long seconds = Long.parseLong(parsed.group(3));
            String millis = parsed.group(4);
            long time = minutes * 60_000 + seconds * 1000
                    + (millis == null ? 0 : Integer.parseInt((millis + "00").substring(0, 3)));
            if (time != timestampMs) {
                continue;
            }
            if (match >= 0) {
                throw new BusinessException("找到多行相同时间与歌词，请使用编辑器逐行校对");
            }
            match = i;
            tag = parsed.group(1);
        }
        if (match < 0) {
            throw new BusinessException("原歌词或时间戳已变化，请刷新后重试");
        }
        lines.set(match, tag + suggestion);
        return String.join("\n", lines);
    }

    private static String fingerprint(String lrc, double offset, Long versionId) {
        String snapshot = versionId + "|" + offset + "|" + lrc;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(snapshot.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("无法计算歌词版本", e);
        }
    }

    private record State(SongLyric stored, String lrc, double offset, String revision, boolean versionMatches) {
    }
}
