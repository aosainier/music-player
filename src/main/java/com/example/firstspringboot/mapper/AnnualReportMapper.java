package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AnnualReportMapper {
    String SELECT_REPORT = """
            SELECT report_json FROM annual_listening_report
            WHERE user_id = #{userId} AND report_year = #{year} AND report_version = #{version}
            """;

    @Select(SELECT_REPORT)
    String find(@Param("userId") long userId, @Param("year") int year, @Param("version") int version);

    @Insert("""
            INSERT INTO annual_listening_report (user_id, report_year, report_version)
            VALUES (#{userId}, #{year}, #{version})
            ON DUPLICATE KEY UPDATE report_version = report_version
            """)
    int ensureRow(@Param("userId") long userId, @Param("year") int year, @Param("version") int version);

    @Select(SELECT_REPORT + " FOR UPDATE")
    String lock(@Param("userId") long userId, @Param("year") int year, @Param("version") int version);

    @Update("""
            UPDATE annual_listening_report SET report_json = #{json}
            WHERE user_id = #{userId} AND report_year = #{year} AND report_version = #{version}
            """)
    int save(@Param("userId") long userId, @Param("year") int year, @Param("version") int version,
             @Param("json") String json);
}
