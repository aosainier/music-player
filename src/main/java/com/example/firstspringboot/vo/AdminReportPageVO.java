package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 管理员端举报记录分页结果。
 */
public record AdminReportPageVO(
        int page,
        int pageSize,
        long total,
        List<AdminReportVO> items
) {
}
