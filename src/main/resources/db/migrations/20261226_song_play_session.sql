CREATE TABLE IF NOT EXISTS song_play_session (
    user_id BIGINT NOT NULL COMMENT '登录用户ID',
    event_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '同一次播放与有效播放事件共用的标识',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    play_duration INT NOT NULL COMMENT '本次播放累计收听秒数',
    created_at DATETIME NOT NULL COMMENT '首次收到进度的时间',
    updated_at DATETIME NOT NULL COMMENT '累计收听时长最近增加的时间',
    PRIMARY KEY (user_id, event_id),
    KEY idx_song_play_session_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人听歌时长会话';
