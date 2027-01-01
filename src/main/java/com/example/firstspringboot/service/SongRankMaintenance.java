package com.example.firstspringboot.service;

import com.example.firstspringboot.enums.DailyRestoreResult;
import java.time.LocalDate;

public interface SongRankMaintenance {

    void summarizeDaily();

    void refreshRanks();

    void restoreOnStartup();

    boolean rebuildRankFromDb(String date);

    DailyRestoreResult restoreClosedDay(LocalDate day);
}
