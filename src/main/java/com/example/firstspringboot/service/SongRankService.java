package com.example.firstspringboot.service;

import com.example.firstspringboot.common.SongPlayRecorded;
import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.vo.SongRankVO;
import com.example.firstspringboot.vo.SongVO;

import java.util.List;

public interface SongRankService {

    void recordPlay(SongPlayRecorded event);

    List<SongVO> ranking();

    List<SongRankVO> list(SongRankType type, int limit);
}
