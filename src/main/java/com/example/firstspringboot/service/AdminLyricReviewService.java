package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AdminLyricApproveDTO;
import com.example.firstspringboot.vo.AdminFailedLyricVO;
import com.example.firstspringboot.vo.AdminLyricReviewVO;
import com.example.firstspringboot.vo.LyricFailureCountVO;
import com.example.firstspringboot.vo.LyricJobStageVO;
import com.example.firstspringboot.vo.LyricVO;
import com.example.firstspringboot.vo.PageVO;

import java.util.List;

public interface AdminLyricReviewService {

    List<LyricJobStageVO> latestStages(long jobId);

    List<LyricFailureCountVO> countFailures(int hours);

    PageVO<AdminLyricReviewVO> listReviewQueue(int page, int pageSize);

    PageVO<AdminFailedLyricVO> listFailedQueue(int page, int pageSize);

    void retryFailedJob(Long jobId);

    void transferFailedJob(Long jobId);

    LyricVO approve(Long songId, AdminLyricApproveDTO request);
}
