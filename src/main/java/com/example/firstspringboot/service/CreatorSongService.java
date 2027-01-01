package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.CreatorSongCreateDTO;
import com.example.firstspringboot.dto.CreatorSongResubmitDTO;
import com.example.firstspringboot.dto.CreatorSongStatusDTO;
import com.example.firstspringboot.vo.CreatorSongVO;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;

public interface CreatorSongService {

    CreatorSongVO createSong(CreatorSongCreateDTO request);

    PageVO<CreatorSongVO> listMySongs(int page, int pageSize);

    CreatorSongVO updatePublishStatus(Long songId, CreatorSongStatusDTO request);

    CreatorSongVO resubmitSong(Long songId, CreatorSongResubmitDTO request);

    CreatorStatsOverviewVO overview();

    SongPlayTrendVO songTrend(Long songId, int days);
}
