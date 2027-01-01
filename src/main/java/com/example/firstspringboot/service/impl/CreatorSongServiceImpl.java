package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.BoundAudioDTO;
import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.dto.DailyPlayStatDTO;
import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.event.SongPlayRecorded;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.CreatorApplicationMapper;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayDailyStatsMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.service.CreatorSongService;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.LyricGenerationService;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.utils.StorageFileValidator;
import com.example.firstspringboot.vo.CreatorSongVO;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.SongDailyTrendPointVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import jakarta.annotation.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 管理创作者的作品发布、审核重提、上下架和播放统计。
 */
@Service("creatorSongService")
public class CreatorSongServiceImpl implements CreatorSongService {

    private static final Set<String> ALLOWED_AUDIO_EXTS = Set.of("mp3", "flac", "wav");
    private static final int MAX_PAGE_SIZE = 100;

    @Resource
    private SongMapper songMapper;

    @Resource
    private SongPlayDailyStatsMapper songPlayDailyStatsMapper;

    @Resource
    private SongLikeMapper songLikeMapper;

    @Resource
    private SongLyricMapper songLyricMapper;

    @Resource
    private SongLyricJobMapper songLyricJobMapper;

    @Resource
    private UserMapper userMapper;

    @Resource
    private CreatorApplicationMapper creatorApplicationMapper;

    @Resource
    private LyricGenerationService lyricGenerationService;

    @Resource
    private FileUploadRecordService fileUploadRecordService;

    @Resource
    private AuditLogService auditLogService;

    @Resource
    private MinioProperties minioProperties;

    private Clock clock = Clock.system(SongPlayRecorded.ZONE);

    @Transactional
    @Override
    public CreatorSongVO createSong(CreatorSongCreateDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        String name = requireTrimmed(request.getName(), "歌名不能为空");
        String audioObjectKey = normalizeAudioObjectKey(request.getAudioObjectKey());
        String coverUrl = normalizeCoverUrl(request.getCoverUrl());
        String album = normalizeOptional(request.getAlbum(), "未知专辑");
        String genre = normalizeOptional(request.getGenre(), null);
        String artist = resolveArtistName(userId, request.getArtist());

        BoundAudioDTO bound = fileUploadRecordService.prepareAudioForSongCreation(userId, audioObjectKey);
        if (bound.isAlreadyBound() && bound.getExistingSongId() != null) {
            Song existing = songMapper.selectById(bound.getExistingSongId());
            if (existing != null) {
                Map<Long, String> statuses = loadLatestJobStatuses(List.of(existing));
                return CreatorSongVO.from(existing, statuses.get(existing.getId()));
            }
        }

        Song song = new Song();
        song.setName(name);
        song.setArtist(artist);
        song.setAlbum(album);
        song.setGenre(genre);
        song.setCover(coverUrl);
        song.setUrl(StorageFileValidator.MINIO_PREFIX + bound.getBucket() + "/" + bound.getFinalKey());
        song.setDuration(request.getDuration());
        song.setPlayCount(0L);
        song.setLikeCount(0L);
        song.setCreatorId(userId);
        song.setAuditStatus(SongAuditStatus.PENDING);
        song.setPublishStatus(SongPublishStatus.OFFLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);

        if (songMapper.insert(song) != 1 || song.getId() == null) {
            throw new BusinessException("创建歌曲失败，请稍后重试");
        }

        fileUploadRecordService.completeSongBind(bound, song.getId());

        if (StringUtils.hasText(request.getRawLyrics())) {
            SongLyric reference = new SongLyric();
            reference.setSongId(song.getId());
            reference.setRawContent(request.getRawLyrics().strip());
            reference.setSource(LyricConstants.MANUAL);
            reference.setLyricOffset(0.0);
            songLyricMapper.insert(reference);
        }

        SongLyricJob job = lyricGenerationService.enqueueForNewSong(song.getId());
        Song saved = songMapper.selectById(song.getId());
        return CreatorSongVO.from(saved != null ? saved : song, job == null ? null : job.getStatus());
    }

    @Override
    public PageVO<CreatorSongVO> listMySongs(int page, int pageSize) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }

        long total = songMapper.selectCount(new LambdaQueryWrapper<Song>()
                .eq(Song::getCreatorId, userId));
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<Song> songs = songMapper.selectList(new LambdaQueryWrapper<Song>()
                .eq(Song::getCreatorId, userId)
                .orderByDesc(Song::getCreateTime, Song::getId)
                .last("LIMIT " + offset + ", " + pageSize));

        Map<Long, String> jobStatusBySong = loadLatestJobStatuses(songs);
        List<CreatorSongVO> items = songs.stream()
                .map(song -> CreatorSongVO.from(song, jobStatusBySong.get(song.getId())))
                .toList();
        return new PageVO<>(page, pageSize, total, items);
    }

    @Transactional
    @Override
    public CreatorSongVO updatePublishStatus(Long songId, CreatorSongStatusDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (request == null || request.getPublishStatus() == null) {
            throw new IllegalArgumentException("上下架状态不能为空");
        }

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (!userId.equals(song.getCreatorId())) {
            throw new AccessDeniedException("无权操作他人的作品");
        }
        if (song.getModerationStatus() == SongModerationStatus.BANNED) {
            throw new BusinessException("该作品已被违规封禁，无法自行上架，请联系管理员复核");
        }
        if (song.getAuditStatus() != SongAuditStatus.APPROVED) {
            throw new BusinessException("仅已审核通过的歌曲支持切换上下架状态");
        }

        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, songId)
                .eq(Song::getCreatorId, userId)
                .eq(Song::getAuditStatus, SongAuditStatus.APPROVED)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .set(Song::getPublishStatus, request.getPublishStatus()));
        if (updated != 1) {
            throw new BusinessException("歌曲状态已变化，请刷新后重试");
        }

        auditLogService.record(
                userId,
                auditLogService.resolveCurrentOperatorRole(),
                AuditTargetType.SONG,
                songId,
                AuditAction.SONG_PUBLISH_CHANGE,
                SongVisibilityUtil.stateSnapshot(song),
                SongVisibilityUtil.stateSnapshot(SongAuditStatus.APPROVED, request.getPublishStatus(), SongModerationStatus.NORMAL),
                null
        );

        Song latest = songMapper.selectById(songId);
        Map<Long, String> jobStatuses = loadLatestJobStatuses(List.of(latest));
        return CreatorSongVO.from(latest, jobStatuses.get(songId));
    }

    @Transactional
    @Override
    public CreatorSongVO resubmitSong(Long songId, CreatorSongResubmitDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (request == null) {
            throw new IllegalArgumentException("重提内容不能为空");
        }

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (!userId.equals(song.getCreatorId())) {
            throw new AccessDeniedException("无权操作他人的作品");
        }
        if (song.getModerationStatus() == SongModerationStatus.BANNED) {
            throw new BusinessException("已封禁歌曲不可直接重提，请联系管理员解封");
        }
        if (song.getAuditStatus() != SongAuditStatus.REJECTED) {
            throw new BusinessException("仅被驳回的歌曲支持修改重提");
        }

        String name = StringUtils.hasText(request.getName()) ? request.getName().strip() : null;
        String artist = StringUtils.hasText(request.getArtist()) ? request.getArtist().strip() : null;
        String album = StringUtils.hasText(request.getAlbum()) ? request.getAlbum().strip() : null;
        String genre = StringUtils.hasText(request.getGenre()) ? request.getGenre().strip() : null;
        String coverUrl = request.getCoverUrl() == null ? null : normalizeCoverUrl(request.getCoverUrl());

        LambdaUpdateWrapper<Song> wrapper = new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, songId)
                .eq(Song::getCreatorId, userId)
                .eq(Song::getAuditStatus, SongAuditStatus.REJECTED)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .set(name != null, Song::getName, name)
                .set(artist != null, Song::getArtist, artist)
                .set(album != null, Song::getAlbum, album)
                .set(genre != null, Song::getGenre, genre)
                .set(request.getDuration() != null, Song::getDuration, request.getDuration())
                .set(coverUrl != null, Song::getCover, coverUrl)
                .set(Song::getAuditStatus, SongAuditStatus.PENDING)
                .set(Song::getPublishStatus, SongPublishStatus.OFFLINE)
                .set(Song::getAuditRemark, null);

        int updated = songMapper.update(null, wrapper);
        if (updated != 1) {
            throw new BusinessException("歌曲状态已变化，请刷新后重试");
        }

        if (StringUtils.hasText(request.getRawLyrics())) {
            String raw = request.getRawLyrics().strip();
            SongLyric existingLyric = songLyricMapper.selectById(songId);
            if (existingLyric == null) {
                SongLyric created = new SongLyric();
                created.setSongId(songId);
                created.setRawContent(raw);
                created.setSource(LyricConstants.MANUAL);
                created.setLyricOffset(0.0);
                songLyricMapper.insert(created);
            } else {
                songLyricMapper.update(null, new LambdaUpdateWrapper<SongLyric>()
                        .eq(SongLyric::getSongId, songId)
                        .set(SongLyric::getRawContent, raw));
            }
        }

        auditLogService.record(
                userId,
                auditLogService.resolveCurrentOperatorRole(),
                AuditTargetType.SONG,
                songId,
                AuditAction.SONG_RESUBMIT,
                SongVisibilityUtil.stateSnapshot(song),
                SongVisibilityUtil.stateSnapshot(SongAuditStatus.PENDING, SongPublishStatus.OFFLINE, SongModerationStatus.NORMAL),
                "驳回后修改重提"
        );

        Song latest = songMapper.selectById(songId);
        Song resultSong = latest != null ? latest : song;
        Map<Long, String> jobStatuses = loadLatestJobStatuses(List.of(resultSong));
        return CreatorSongVO.from(resultSong, jobStatuses.get(songId));
    }

    @Override
    public CreatorStatsOverviewVO overview() {
        Long creatorId = LoginUserContext.requireLoginId("请先登录");
        long songCount = songMapper.selectCount(new LambdaQueryWrapper<Song>()
                .eq(Song::getCreatorId, creatorId));
        if (songCount <= 0) {
            return new CreatorStatsOverviewVO(0L, 0L, 0L, 0L);
        }

        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        long totalPlayCount = songPlayDailyStatsMapper.sumEffectivePlaysByCreator(creatorId);
        long totalLikeCount = songLikeMapper.countByCreatorId(creatorId);
        long yesterdayPlayCount = songPlayDailyStatsMapper.sumEffectivePlaysByCreatorOnDate(creatorId, yesterday);
        return new CreatorStatsOverviewVO(songCount, totalPlayCount, totalLikeCount, yesterdayPlayCount);
    }

    @Override
    public SongPlayTrendVO songTrend(Long songId, int days) {
        Long creatorId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (days != 7 && days != 30) {
            throw new IllegalArgumentException("统计天数仅支持 7 或 30");
        }

        Song song = songMapper.selectById(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (!creatorId.equals(song.getCreatorId())) {
            throw new AccessDeniedException("无权查看他人的作品数据");
        }

        LocalDate endDate = LocalDate.now(clock).minusDays(1);
        LocalDate startDate = endDate.minusDays(days - 1L);
        List<DailyPlayStatDTO> rows = songPlayDailyStatsMapper.selectDailyTrendBySong(songId, startDate, endDate);

        Map<LocalDate, Long> playsByDate = new HashMap<>();
        if (rows != null) {
            for (DailyPlayStatDTO row : rows) {
                if (row != null && row.getStatDate() != null) {
                    long count = row.getPlayCount() == null ? 0L : row.getPlayCount();
                    playsByDate.put(row.getStatDate(), count);
                }
            }
        }

        List<SongDailyTrendPointVO> trend = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            LocalDate date = startDate.plusDays(i);
            trend.add(new SongDailyTrendPointVO(date, playsByDate.getOrDefault(date, 0L)));
        }

        long likeCount = songLikeMapper.countBySongId(songId);
        return new SongPlayTrendVO(song.getId(), song.getName(), days, likeCount, List.copyOf(trend));
    }

    private Map<Long, String> loadLatestJobStatuses(List<Song> songs) {
        if (songs.isEmpty()) {
            return Map.of();
        }
        List<Long> songIds = songs.stream().map(Song::getId).toList();
        List<SongLyricJob> jobs = songLyricJobMapper.findLatestBySongIds(songIds);
        Map<Long, String> result = new HashMap<>();
        if (jobs != null) {
            for (SongLyricJob job : jobs) {
                result.put(job.getSongId(), job.getStatus());
            }
        }
        return result;
    }

    private String resolveArtistName(Long userId, String providedArtist) {
        if (StringUtils.hasText(providedArtist)) {
            return providedArtist.strip();
        }
        CreatorApplication approved = creatorApplicationMapper.selectOne(new LambdaQueryWrapper<CreatorApplication>()
                .eq(CreatorApplication::getUserId, userId)
                .eq(CreatorApplication::getStatus, CreatorApplicationStatus.APPROVED)
                .orderByDesc(CreatorApplication::getUpdatedAt, CreatorApplication::getId)
                .last("LIMIT 1"));
        if (approved != null && StringUtils.hasText(approved.getArtistName())) {
            return approved.getArtistName().strip();
        }
        User user = userMapper.selectById(userId);
        if (user != null) {
            if (StringUtils.hasText(user.getNickname())) {
                return user.getNickname().strip();
            }
            if (StringUtils.hasText(user.getUsername())) {
                return user.getUsername().strip();
            }
        }
        return "未知歌手";
    }

    private static String requireTrimmed(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }
        return value.strip();
    }

    private static String normalizeOptional(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value.strip() : defaultValue;
    }

    private static String normalizeAudioObjectKey(String rawKey) {
        String key = requireTrimmed(rawKey, "音频对象键不能为空");
        if (key.startsWith("/") || key.contains("\\") || key.contains("..") || key.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("音频对象键格式不合法");
        }
        int dot = key.lastIndexOf('.');
        int slash = key.lastIndexOf('/');
        if (dot <= slash || dot == key.length() - 1) {
            throw new IllegalArgumentException("音频仅支持 mp3、flac 或 wav 格式");
        }
        String ext = key.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_AUDIO_EXTS.contains(ext)) {
            throw new IllegalArgumentException("音频仅支持 mp3、flac 或 wav 格式");
        }
        return key;
    }

    private static String normalizeCoverUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            return null;
        }
        String url = rawUrl.strip();
        if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("/uploads/")) {
            throw new IllegalArgumentException("封面地址须以 http://、https:// 或 /uploads/ 开头");
        }
        return url;
    }
}
