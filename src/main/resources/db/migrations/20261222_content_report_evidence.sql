-- 先选择应用数据库并完成创作者审核相关迁移。
SET @content_report_ddl = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'content_report'
          AND column_name = 'target_evidence'
    ),
    'DO 0',
    'ALTER TABLE content_report ADD COLUMN target_evidence TEXT DEFAULT NULL COMMENT ''提交举报时保存的内容证据'''
);
PREPARE content_report_stmt FROM @content_report_ddl;
EXECUTE content_report_stmt;
DEALLOCATE PREPARE content_report_stmt;
