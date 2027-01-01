package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.RankRebuildResultDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface AdminRankRebuildMapper {

    RankRebuildResultDTO find(@Param("day") LocalDate day);

    void record(@Param("day") LocalDate day, @Param("result") RankRebuildResultDTO result);
}
