package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AnnualReportMapper {

    String find(
            @Param("userId") long userId,
            @Param("year") int year,
            @Param("version") int version);

    int ensureRow(
            @Param("userId") long userId,
            @Param("year") int year,
            @Param("version") int version);

    String lock(
            @Param("userId") long userId,
            @Param("year") int year,
            @Param("version") int version);

    int save(
            @Param("userId") long userId,
            @Param("year") int year,
            @Param("version") int version,
            @Param("json") String json);
}
