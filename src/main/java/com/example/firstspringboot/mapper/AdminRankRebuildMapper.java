package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

@Mapper
public interface AdminRankRebuildMapper {

    @Select("""
            SELECT updated_at, attempted_at, status FROM rank_daily_rebuild WHERE stat_date = #{day}
            """)
    @ConstructorArgs({
            @Arg(column = "updated_at", javaType = Long.class),
            @Arg(column = "attempted_at", javaType = Long.class),
            @Arg(column = "status", javaType = String.class)
    })
    RebuildResult find(@Param("day") LocalDate day);

    @Insert("""
            INSERT INTO rank_daily_rebuild (stat_date, updated_at, attempted_at, status)
            VALUES (#{day}, #{result.updatedAt}, #{result.attemptedAt}, #{result.status})
            ON DUPLICATE KEY UPDATE
                updated_at = GREATEST(COALESCE(VALUES(updated_at), 0), COALESCE(updated_at, 0)),
                status = IF(VALUES(attempted_at) >= attempted_at, VALUES(status), status),
                attempted_at = GREATEST(VALUES(attempted_at), attempted_at)
            """)
    void record(@Param("day") LocalDate day, @Param("result") RebuildResult result);

    record RebuildResult(Long updatedAt, Long attemptedAt, String status) {
    }
}
