package com.example.firstspringboot.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayTrendVO {

    private Long songId;
    private String songName;
    private int days;
    private long likeCount;
    private List<SongDailyTrendPointVO> trend;
}
