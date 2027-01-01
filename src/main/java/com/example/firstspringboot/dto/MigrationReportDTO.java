package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 历史资源迁移结果
 */
@Data
@AllArgsConstructor
public class MigrationReportDTO {

    private int avatarsMigrated;

    private int coversMigrated;

    private int audiosMigrated;

    private int totalManifestEntries;

    private List<String> errors;
}
