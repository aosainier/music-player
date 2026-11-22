package com.example.firstspringboot.service;

import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.service.LyricAudioService.AudioVersion;

/** 查询或提交歌词生成任务，并提供歌词校验所需的可信原文。 */
public interface LyricGenerationService {

    String READY = "ready";
    String REVIEW = "review";

    SongLyricJob findOrEnqueue(Long songId, AudioVersion audio, String reference, boolean retryFailed);

    String trustedReference(SongLyric lyric);
}
