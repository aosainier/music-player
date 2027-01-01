package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.AnnualListeningStatsVO;
import com.example.firstspringboot.vo.AnnualPortraitVO;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;

public interface UserListeningService {

    PageVO<PlayHistoryItemVO> history(int page, int pageSize, boolean deduplicate);

    ListeningReportVO report();

    AnnualListeningStatsVO statistics(int year);

    AnnualReportSnapshotVO annualReport(int year, boolean rebuild);

    AnnualPortraitVO describe(AnnualListeningStatsVO stats);
}
