package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 年度报告页面，画像在快照事务提交后生成。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnnualReportVO {

    @JsonUnwrapped
    private AnnualReportSnapshotVO report;

    private AnnualPortraitVO portrait;
}
