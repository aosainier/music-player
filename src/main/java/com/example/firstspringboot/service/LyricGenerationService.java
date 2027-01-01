package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;

/** 查询或提交歌词生成任务，并提供歌词校验所需的可信原文。 */
public interface LyricGenerationService {

    SongLyricJob findOrEnqueue(Long songId, AudioVersionDTO audio, String reference, boolean retryFailed);

    /** 为创作者新入库的作品主动预入队一条异步 AI 歌词生成任务（不占用匿名 IP 限流额度）。 */
    SongLyricJob enqueueForNewSong(Long songId);

    void pollForJobs();

    void processNext();

    void processDispatchedJob(long jobId);

    String trustedReference(SongLyric lyric);
}
