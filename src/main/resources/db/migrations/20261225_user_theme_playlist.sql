-- 私有主题歌单（现有系统歌单及其关系表保持独立）
CREATE TABLE IF NOT EXISTS user_theme_playlist (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    query_text VARCHAR(300) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_theme_playlist_owner (user_id, id),
    CONSTRAINT fk_theme_playlist_owner FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户私有主题歌单';

CREATE TABLE IF NOT EXISTS user_theme_playlist_song (
    id BIGINT NOT NULL AUTO_INCREMENT,
    playlist_id BIGINT NOT NULL,
    song_id BIGINT NOT NULL,
    sort INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_theme_playlist_song (playlist_id, song_id),
    UNIQUE KEY uk_theme_playlist_order (playlist_id, sort),
    KEY idx_theme_playlist_song (song_id),
    CONSTRAINT fk_theme_playlist_song_list FOREIGN KEY (playlist_id) REFERENCES user_theme_playlist(id) ON DELETE CASCADE,
    CONSTRAINT fk_theme_playlist_song_song FOREIGN KEY (song_id) REFERENCES song(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主题歌单歌曲及顺序';
