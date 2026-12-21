-- 为歌曲表补充可选曲风字段（可重复执行，不影响已有数据）。
SET @song_genre_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE()
          AND table_name = 'song'
          AND column_name = 'genre'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN genre VARCHAR(64) DEFAULT NULL COMMENT ''曲风'' AFTER album'
);
PREPARE song_genre_stmt FROM @song_genre_sql;
EXECUTE song_genre_stmt;
DEALLOCATE PREPARE song_genre_stmt;
