package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.LyricJobDispatchDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface LyricJobOutboxMapper {
    @Select("""
            SELECT job_id AS jobId, dispatch_after AS dispatchAfter
            FROM lyric_job_outbox
            WHERE dispatch_after <= #{now}
            ORDER BY dispatch_after, job_id LIMIT #{limit}
            """)
    List<LyricJobDispatchDTO> due(@Param("now") long now, @Param("limit") int limit);

    @Update("""
            UPDATE lyric_job_outbox SET dispatch_after = #{next}
            WHERE job_id = #{id} AND dispatch_after = #{previous}
            """)
    int postpone(@Param("id") long id, @Param("previous") long previous, @Param("next") long next);
}
