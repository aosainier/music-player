CREATE TABLE IF NOT EXISTS song_play_hour (
    user_id BIGINT NOT NULL COMMENT '登录用户ID',
    event_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '播放会话标识',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    hour_start DATETIME NOT NULL COMMENT '收听所在小时的整点（北京时间）',
    play_duration INT NOT NULL COMMENT '本次会话在该小时内的累计收听秒数',
    last_played_at DATETIME(3) NOT NULL COMMENT '该小时内最后一次收听采样时间（北京时间）',
    PRIMARY KEY (user_id, event_id, hour_start),
    KEY idx_song_play_hour_user_start (user_id, hour_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='播放会话分小时收听明细';
