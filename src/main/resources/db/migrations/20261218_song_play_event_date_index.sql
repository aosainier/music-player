-- 在已有播放事件明细表上补齐按日期汇总使用的索引。
SET @song_play_event_index_sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
          AND table_name = 'song_play_event'
          AND index_name = 'idx_song_play_event_created_song'
    ),
    'DO 0',
    'ALTER TABLE song_play_event ADD INDEX idx_song_play_event_created_song (created_at, song_id)'
);

PREPARE song_play_event_index_stmt FROM @song_play_event_index_sql;
EXECUTE song_play_event_index_stmt;
DEALLOCATE PREPARE song_play_event_index_stmt;
