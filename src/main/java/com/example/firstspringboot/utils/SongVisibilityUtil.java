package com.example.firstspringboot.utils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

/**
 * 歌曲公开可见性统一判定与查询条件工具。
 * 搜索、歌单、排行榜、播放地址签发等公开路径共用本规则。
 */
public final class SongVisibilityUtil {

    private SongVisibilityUtil() {
    }

    public static boolean isPubliclyVisible(Song song) {
        return song != null
                && song.getAuditStatus() == SongAuditStatus.APPROVED
                && song.getPublishStatus() == SongPublishStatus.ONLINE
                && song.getModerationStatus() == SongModerationStatus.NORMAL;
    }

    public static LambdaQueryWrapper<Song> applyPublicFilter(LambdaQueryWrapper<Song> wrapper) {
        return wrapper
                .eq(Song::getAuditStatus, SongAuditStatus.APPROVED)
                .eq(Song::getPublishStatus, SongPublishStatus.ONLINE)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL);
    }

    public static LambdaQueryWrapper<Song> publicQuery() {
        return applyPublicFilter(new LambdaQueryWrapper<>());
    }

    public static String stateSnapshot(Song song) {
        if (song == null) {
            return null;
        }
        return stateSnapshot(song.getAuditStatus(), song.getPublishStatus(), song.getModerationStatus());
    }

    public static String stateSnapshot(SongAuditStatus auditStatus,
                                       SongPublishStatus publishStatus,
                                       SongModerationStatus moderationStatus) {
        return "audit=" + auditStatus + ",publish=" + publishStatus + ",moderation=" + moderationStatus;
    }
}
