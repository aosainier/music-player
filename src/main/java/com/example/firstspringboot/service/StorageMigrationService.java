package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.MigrationOptionsDTO;
import com.example.firstspringboot.dto.MigrationReportDTO;
import com.example.firstspringboot.dto.RollbackReportDTO;

import java.io.IOException;
import java.nio.file.Path;

public interface StorageMigrationService {

    MigrationReportDTO migrateLegacyAssets(MigrationOptionsDTO options) throws IOException;

    RollbackReportDTO rollback(Path manifestPath) throws IOException;
}
