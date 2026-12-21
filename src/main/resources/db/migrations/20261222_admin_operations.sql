-- 先选择 music 库。重复运行不会重置歌词任务或榜单记录。
SET @admin_operations_ddl = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song_lyric_job' AND column_name = 'failure_reason'
    ),
    'DO 0',
    'ALTER TABLE song_lyric_job ADD COLUMN failure_reason VARCHAR(32) DEFAULT NULL'
);
PREPARE admin_operations_stmt FROM @admin_operations_ddl;
EXECUTE admin_operations_stmt;
DEALLOCATE PREPARE admin_operations_stmt;

CREATE TABLE IF NOT EXISTS rank_daily_rebuild (
    stat_date DATE PRIMARY KEY,
    updated_at BIGINT DEFAULT NULL,
    attempted_at BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='日榜手工恢复状态';
