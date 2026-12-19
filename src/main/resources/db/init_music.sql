-- =====================================================================
-- music 库全量初始化脚本（全新建库用：新机器/部署）
-- 对已有库可重跑：已存在的表跳过建表，按需补建播放日期索引，测试数据仅在缺失时插入
-- =====================================================================

-- 1. 建库（不存在才建，不删库）
CREATE DATABASE IF NOT EXISTS music
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE music;

-- 2. 用户表（不存在才建）
CREATE TABLE IF NOT EXISTS user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '登录账号',
    password VARCHAR(255) NOT NULL COMMENT '密码',
    nickname VARCHAR(50) DEFAULT NULL COMMENT '昵称',
    avatar VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    gender TINYINT DEFAULT 0 COMMENT '性别：0未知，1男，2女',
    birthday DATE DEFAULT NULL COMMENT '生日',
    email VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    phone VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    UNIQUE KEY uk_user_phone (phone),
    province VARCHAR(50) DEFAULT NULL COMMENT '省份',
    city VARCHAR(50) DEFAULT NULL COMMENT '城市',
    signature VARCHAR(200) DEFAULT NULL COMMENT '个人简介',
    status TINYINT DEFAULT 1 COMMENT '状态：1正常，0禁用',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COMMENT='用户表';

-- 3. 歌曲表
CREATE TABLE IF NOT EXISTS song (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '歌曲ID',
    name VARCHAR(200) NOT NULL COMMENT '歌名',
    artist VARCHAR(100) DEFAULT '未知歌手' COMMENT '歌手',
    album VARCHAR(200) DEFAULT '未知专辑' COMMENT '专辑',
    cover VARCHAR(500) DEFAULT NULL COMMENT '封面地址',
    url VARCHAR(500) NOT NULL COMMENT '音频地址（统一 /uploads/music/{文件名}）',
    duration INT DEFAULT NULL COMMENT '时长（秒），空则前端显示 --',
    play_count BIGINT NOT NULL DEFAULT 0 COMMENT '播放次数，排行榜数据源',
    like_count BIGINT NOT NULL DEFAULT 0 COMMENT '喜欢次数，冗余自 song_like',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COMMENT='歌曲表';

-- 4. 歌词表（lyric_offset/raw_content/align_status 已内联）
CREATE TABLE IF NOT EXISTS song_lyric (
    song_id BIGINT PRIMARY KEY COMMENT '歌曲ID',
    lrc_content MEDIUMTEXT COMMENT 'LRC歌词原文',
    source VARCHAR(32) DEFAULT 'manual' COMMENT '来源：manual/file/file-plain/align',
    lyric_offset DECIMAL(8,3) NOT NULL DEFAULT 0.000 COMMENT '整体时间偏移（秒）',
    raw_content MEDIUMTEXT COMMENT '原始正确歌词纯文本，每行一句',
    align_status VARCHAR(16) NOT NULL DEFAULT 'none' COMMENT '对齐状态：none/processing/success/failed',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    CONSTRAINT fk_lyric_song FOREIGN KEY (song_id) REFERENCES song (id) ON DELETE CASCADE
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COMMENT='歌曲歌词表';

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

-- 5. 歌单表（系统歌单，无 user_id）
CREATE TABLE IF NOT EXISTS `playlist` (
    `id`          bigint NOT NULL AUTO_INCREMENT COMMENT '歌单ID',
    `name`        varchar(100) NOT NULL COMMENT '歌单名',
    `cover`       varchar(500) NULL COMMENT '封面地址',
    `description` varchar(500) NULL COMMENT '简介',
    `sort`        int NOT NULL DEFAULT 0 COMMENT '展示顺序，小在前',
    `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌单表';

-- 6. 歌单-歌曲关系表
CREATE TABLE IF NOT EXISTS `playlist_song` (
    `id`          bigint NOT NULL AUTO_INCREMENT,
    `playlist_id` bigint NOT NULL COMMENT '歌单ID',
    `song_id`     bigint NOT NULL COMMENT '歌曲ID',
    `sort`        int NOT NULL DEFAULT 0 COMMENT '歌单内排序，小在前',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_playlist_song` (`playlist_id`, `song_id`),
    KEY `idx_song` (`song_id`),
    CONSTRAINT `fk_ps_playlist` FOREIGN KEY (`playlist_id`) REFERENCES `playlist`(`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_ps_song` FOREIGN KEY (`song_id`) REFERENCES `song`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌单歌曲关系表';

-- 评论模块表结构：仅补建缺失表，不删除或修改已有评论数据。
CREATE TABLE IF NOT EXISTS song_comment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '评论ID',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    user_id BIGINT DEFAULT NULL COMMENT '评论用户ID',
    parent_id BIGINT DEFAULT NULL COMMENT '顶层评论ID，NULL表示顶层评论',
    content VARCHAR(1000) NOT NULL COMMENT '正文或删除占位文字',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    PRIMARY KEY (id),
    KEY idx_song (song_id, parent_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌曲评论和回复';

CREATE TABLE IF NOT EXISTS song_comment_like (
    comment_id BIGINT NOT NULL COMMENT '评论ID',
    user_id BIGINT NOT NULL COMMENT '点赞用户ID',
    PRIMARY KEY (comment_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论点赞';

-- 歌曲喜欢表（迷你条/歌词页爱心数据源，song.like_count 为冗余计数）
CREATE TABLE IF NOT EXISTS song_like (
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    user_id BIGINT NOT NULL COMMENT '喜欢用户ID',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (song_id, user_id),
    KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌曲喜欢';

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
    KEY idx_song_play_event_song_created (song_id, created_at),
    KEY idx_song_play_event_created_song (created_at, song_id)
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

-- 兼容已有播放事件表。CREATE TABLE IF NOT EXISTS 不会补齐索引。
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

-- 7/8. 测试歌曲 + 自创测试歌词（不存在才插入，绝不动现有歌曲；
--      不内置任何账号，演示账号请通过注册接口创建）
INSERT INTO song (id, name, artist, album, url)
SELECT 1, '测试歌曲', '测试歌手', '测试专辑', '/uploads/music/test.mp3'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM song WHERE id = 1);

INSERT INTO song_lyric (song_id, lrc_content, source)
SELECT 1, '[00:01.00]清晨的光落在窗台\n[00:05.00]微风翻动旧书页\n[00:09.00]测试歌词轻轻唱\n[00:13.00]旋律伴着咖啡香', 'manual'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM song_lyric WHERE song_id = 1);

-- 9. 验证
SELECT id, name, url, duration, play_count FROM song;
SELECT COUNT(*) AS playlist_tables FROM information_schema.tables
WHERE table_schema = 'music' AND table_name IN ('playlist', 'playlist_song');

-- 持久化认证会话
CREATE TABLE IF NOT EXISTS user_session (
    user_id BIGINT NOT NULL PRIMARY KEY COMMENT '每个账号一个有效登录会话',
    family VARCHAR(32) NOT NULL,
    credential_version CHAR(64) NOT NULL COMMENT '签发时密码哈希的SHA256摘要',
    access_jti VARCHAR(32) NOT NULL,
    refresh_jti VARCHAR(32) NOT NULL,
    previous_refresh_jti VARCHAR(32) DEFAULT NULL,
    previous_valid_until BIGINT DEFAULT NULL,
    issued_at BIGINT NOT NULL,
    access_expires_at BIGINT NOT NULL,
    refresh_expires_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='持久化认证会话';
