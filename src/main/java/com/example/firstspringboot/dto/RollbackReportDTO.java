package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 历史资源迁移回滚结果
 */
@Data
@AllArgsConstructor
public class RollbackReportDTO {

    private int totalEntries;

    private int restored;

    private int skipped;

    private List<String> errors;
}
