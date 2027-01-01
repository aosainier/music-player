package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AdminReportHandleDTO;
import com.example.firstspringboot.dto.ContentReportCreateDTO;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.vo.AdminReportVO;
import com.example.firstspringboot.vo.ContentReportVO;
import com.example.firstspringboot.vo.MyReportVO;
import com.example.firstspringboot.vo.PageVO;

public interface ContentReportService {

    ContentReportVO submitReport(ContentReportCreateDTO request);

    PageVO<MyReportVO> listMyReports(int page, int pageSize);

    PageVO<AdminReportVO> listReports(ContentReportStatus status, ContentReportTargetType targetType,
                                         int page, int pageSize);

    AdminReportVO handleReport(Long reportId, AdminReportHandleDTO request);
}
