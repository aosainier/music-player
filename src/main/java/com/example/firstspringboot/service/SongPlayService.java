package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.PlayReportDTO;

public interface SongPlayService {

    void saveProgress(PlayReportDTO progress, Long userId);

    void report(PlayReportDTO report, Long userId, String clientIp);
}
