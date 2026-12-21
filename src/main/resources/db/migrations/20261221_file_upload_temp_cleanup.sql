-- 先选择应用数据库并执行 20261220_file_upload_record.sql。
-- 保持 BOUND 状态用于重复提交的幂等查询，单独跟踪临时对象清理。
SET @file_upload_cleanup_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'file_upload_record'
          AND column_name = 'temp_cleaned_at'
    ),
    'DO 0',
    'ALTER TABLE file_upload_record ADD COLUMN temp_cleaned_at DATETIME DEFAULT NULL COMMENT ''临时对象已清理时间'''
);
PREPARE file_upload_cleanup_stmt FROM @file_upload_cleanup_sql;
EXECUTE file_upload_cleanup_stmt;
DEALLOCATE PREPARE file_upload_cleanup_stmt;
