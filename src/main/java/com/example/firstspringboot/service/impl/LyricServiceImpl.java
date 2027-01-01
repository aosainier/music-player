package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.LyricCacheService;
import com.example.firstspringboot.service.LyricGenerationService;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.utils.LrcUtil;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.vo.LyricVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Service
public class LyricServiceImpl implements LyricService {

    @Resource
    private SongLyricMapper songLyricMapper;

    @Resource
    private SongMapper songMapper;

    @Resource
    private SongLyricJobMapper songLyricJobMapper;

    @Resource
    private LyricCacheService lyricCacheService;

    @Resource
    private LyricAudioService lyricAudioService;

    @Resource
    private LyricGenerationService lyricGenerationService;

    @Resource
    private LyricProperties lyricProperties;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public LyricVO getPublicLyric(Long songId) {
        return isPublic(songId) ? getLyricBySongId(songId) : new LyricVO(songId, "");
    }

    @Override
    public LyricVO refreshPublicLyric(Long songId, boolean force) {
        return isPublic(songId) ? refreshLyric(songId, force) : new LyricVO(songId, "");
    }

    private boolean isPublic(Long songId) {
        return SongVisibilityUtil.isPubliclyVisible(songMapper.selectById(songId));
    }

    @Override
    public LyricVO getLyricBySongId(Long songId) {
        return readLyric(songId, false, false);
    }

    private LyricVO readLyric(Long songId, boolean refreshCache, boolean retryFailed) {
        SongLyric stored = songLyricMapper.selectById(songId);
        String reference = lyricGenerationService.trustedReference(stored);
        Double offset = stored == null ? null : stored.getLyricOffset();
        if (isPublishedManual(stored, reference)) {
            // 手工版本优先于按音源版本缓存的 AI 歌词。
            return publish(null, songId, stored.getLrcContent(), offset);
        }

        AudioVersionDTO audio = lyricAudioService.resolve(songId);
        String key = audio == null ? null : RedisKeyConstants.PUBLISHED_LYRIC + songId + ":" + audio.getVersion();
        if (key != null) {
            if (refreshCache) {
                lyricCacheService.evict(key);
            } else {
                LyricVO cached = readCache(key);
                if (cached != null && songId.equals(cached.getSongId())) {
                    return cached;
                }
            }
        }

        if (audio != null) {
            var sidecarLrc = lyricAudioService.readSidecarLrc(audio);
            if (sidecarLrc.isPresent()) {
                return publish(key, songId, sidecarLrc.get(), offset);
            }
        }
        if (stored != null && LrcUtil.hasConflictingText(stored.getLrcContent(), reference)) {
            return new LyricVO(songId, "", 0.0, LyricConstants.REVIEW);
        }
        if (audio == null) {
            return new LyricVO(songId, "");
        }
        SongLyricJob job = lyricProperties.getGeneration().isEnabled()
                ? lyricGenerationService.findOrEnqueue(songId, audio, reference, retryFailed)
                : songLyricJobMapper.find(songId, audio.getVersion());
        if (job == null) {
            return new LyricVO(songId, "");
        }
        if (LyricConstants.READY.equals(job.getStatus()) && !reference.isBlank()
                && Objects.equals(reference, job.getReferenceText()) && LrcUtil.hasTimingsForAllLines(job.getLrcContent())) {
            return publish(key, songId, job.getLrcContent(), offset);
        }
        LyricVO result = new LyricVO(songId, "");
        if (lyricProperties.getGeneration().isEnabled()) {
            result.setStatus(LyricConstants.READY.equals(job.getStatus())
                    ? LyricConstants.REVIEW : job.getStatus());
        }
        return result;
    }

    private boolean isPublishedManual(SongLyric lyric, String reference) {
        return lyric != null && !reference.isBlank() && LyricConstants.MANUAL.equals(lyric.getSource())
                && LrcUtil.hasTimingsForAllLines(lyric.getLrcContent())
                && reference.equals(LrcUtil.stripToRaw(lyric.getLrcContent()));
    }

    private LyricVO readCache(String key) {
        String cached = lyricCacheService.get(key);
        if (cached == null) {
            return null;
        }
        try {
            LyricVO result = objectMapper.readValue(cached, LyricVO.class);
            return result != null && LyricConstants.READY.equals(result.getStatus()) ? result : null;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private LyricVO publish(String key, Long songId, String lrc, Double offset) {
        LyricVO result = new LyricVO(songId, lrc, offset == null ? 0.0 : offset, LyricConstants.READY);
        if (key != null) {
            try {
                lyricCacheService.put(key, objectMapper.writeValueAsString(result),
                        lyricProperties.getGeneration().getCacheSeconds(), TimeUnit.SECONDS);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("歌词缓存序列化失败", e);
            }
        }
        return result;
    }

    @Override
    public LyricVO getLyricByName(String name, String artist) {
        if (name == null || name.isBlank()) {
            return new LyricVO(null, "");
        }
        LambdaQueryWrapper<Song> query = SongVisibilityUtil.applyPublicFilter(new LambdaQueryWrapper<Song>())
                .eq(Song::getName, name.trim());
        if (artist != null && !artist.isBlank()) {
            query.eq(Song::getArtist, artist.trim());
        }
        // 同名的录音室版、现场版不能互相借用歌词。
        var songs = songMapper.selectList(query.last("LIMIT 2"));
        return songs.size() == 1 ? getLyricBySongId(songs.get(0).getId()) : new LyricVO(null, "");
    }

    @Override
    public LyricVO refreshLyric(Long songId, boolean force) {
        return readLyric(songId, true, force);
    }
}
