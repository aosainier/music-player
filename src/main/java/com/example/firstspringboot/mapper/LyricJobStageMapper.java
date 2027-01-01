package com.example.firstspringboot.mapper;

import com.example.firstspringboot.vo.LyricFailureCountVO;
import com.example.firstspringboot.vo.LyricJobStageVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LyricJobStageMapper {

    int recordRunningStage(
            @Param("id") long id,
            @Param("token") String token,
            @Param("now") long now,
            @Param("stage") String stage);

    List<LyricJobStageVO> latestStages(@Param("jobId") long jobId);

    List<LyricFailureCountVO> countFailures(@Param("hours") int hours);
}
