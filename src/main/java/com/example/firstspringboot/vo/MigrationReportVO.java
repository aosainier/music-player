package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MigrationReportVO {

    private int avatarsMigrated;
    private int coversMigrated;
    private int audiosMigrated;
    private int totalManifestEntries;
    private List<String> errors;
}
