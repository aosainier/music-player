package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.MigrationOptionsDTO;
import com.example.firstspringboot.vo.MigrationReportVO;
import com.example.firstspringboot.vo.RollbackReportVO;

import java.io.IOException;
import java.nio.file.Path;

public interface StorageMigrationService {

    MigrationReportVO migrateLegacyAssets(MigrationOptionsDTO options) throws IOException;

    RollbackReportVO rollback(Path manifestPath) throws IOException;
}
