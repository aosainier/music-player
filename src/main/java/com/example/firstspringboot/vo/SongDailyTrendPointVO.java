package com.example.firstspringboot.vo;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongDailyTrendPointVO {

    private LocalDate date;
    private long playCount;
}
