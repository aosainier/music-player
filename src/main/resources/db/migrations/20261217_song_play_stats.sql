CREATE TABLE IF NOT EXISTS song_play_event (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '播放事件幂等标识',
    user_id BIGINT DEFAULT NULL COMMENT '用户ID，游客可为空',
    device_id VARCHAR(64) DEFAULT NULL COMMENT '设备标识',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    play_duration INT NOT NULL COMMENT '有效播放时长（秒）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_song_play_event_event_id (event_id),
    KEY idx_song_play_event_user_created (user_id, created_at),
    KEY idx_song_play_event_song_created (song_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='有效播放事件明细';

CREATE TABLE IF NOT EXISTS song_play_daily_stats (
    id BIGINT NOT NULL AUTO_INCREMENT,
    stat_date DATE NOT NULL COMMENT '统计日期',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    play_count INT NOT NULL DEFAULT 0 COMMENT '有效播放次数',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_song_play_daily_stats_date_song (stat_date, song_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌曲每日有效播放汇总';
