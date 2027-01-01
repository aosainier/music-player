package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.LyricJobDispatchDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LyricJobOutboxMapper {

    List<LyricJobDispatchDTO> due(@Param("now") long now, @Param("limit") int limit);

    int postpone(
            @Param("id") long id,
            @Param("previous") long previous,
            @Param("next") long next);
}
