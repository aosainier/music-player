package com.example.firstspringboot.vo;

import java.util.List;

public record AdminFailedLyricPageVO(int page, int pageSize, long total, List<FailedLyric> items) {

    public record FailedLyric(Long jobId, Long songId, String songName, String artist, int attempts,
                              String failureReason) {
    }
}
