-- 歌词版本与单行纠错记录。选择 music 数据库后执行，可重复运行。
CREATE TABLE IF NOT EXISTS lyric_version (
    id BIGINT NOT NULL AUTO_INCREMENT,
    song_id BIGINT NOT NULL,
    editor_id BIGINT NOT NULL,
    action ENUM('BASELINE','EDIT','CORRECTION','ROLLBACK','REVIEW') NOT NULL,
    lrc_content MEDIUMTEXT NOT NULL,
    lyric_offset DOUBLE NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_lyric_version_song (song_id, id),
    CONSTRAINT fk_lyric_version_song FOREIGN KEY (song_id) REFERENCES song(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS lyric_correction (
    id BIGINT NOT NULL AUTO_INCREMENT,
    song_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    timestamp_ms BIGINT NOT NULL,
    original_text VARCHAR(1000) NOT NULL,
    suggested_text VARCHAR(1000) NOT NULL,
    base_revision CHAR(64) NOT NULL,
    status ENUM('PENDING','APPLIED','DISMISSED') NOT NULL DEFAULT 'PENDING',
    reviewed_by BIGINT DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at DATETIME DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_lyric_correction_song (song_id, status, id),
    KEY idx_lyric_correction_reporter (reporter_id, song_id, status, timestamp_ms),
    CONSTRAINT fk_lyric_correction_song FOREIGN KEY (song_id) REFERENCES song(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
