package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.AnnualListeningRowDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AnnualListeningMapper {
    /** 按北京时间的左闭右开区间汇总，每行保留当天的小时与歌曲维度。 */
    List<AnnualListeningRowDTO> selectDaily(@Param("userId") long userId,
                                         @Param("from") LocalDateTime from,
                                         @Param("until") LocalDateTime until);
}
