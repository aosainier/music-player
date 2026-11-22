CREATE TABLE IF NOT EXISTS song_lyric_job (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    song_id BIGINT NOT NULL,
    audio_version CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    attempts INT NOT NULL DEFAULT 0,
    available_at BIGINT NOT NULL DEFAULT 0,
    lease_until BIGINT NOT NULL DEFAULT 0,
    execution_token CHAR(36),
    reference_text MEDIUMTEXT,
    lrc_content MEDIUMTEXT,
    UNIQUE KEY uk_lyric_job_version (song_id, audio_version),
    KEY idx_lyric_job_dispatch (status, available_at, lease_until),
    CONSTRAINT fk_lyric_job_song FOREIGN KEY (song_id) REFERENCES song(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
