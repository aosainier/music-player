-- =====================================================================
-- music 库全量初始化脚本（全新建库用：新机器/部署）
-- MySQL 8.0.29+，使用支持 DELIMITER 的客户端，执行账号需有 TRIGGER 权限。
-- 新库已包含截至 20261228 的结构。已有库按版本执行 migrations，勿用本脚本升级。
-- =====================================================================

-- 1. 建库（不存在才建，不删库）
CREATE DATABASE IF NOT EXISTS music
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE music;
SET NAMES utf8mb4;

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
    `role` ENUM('USER', 'CREATOR', 'ADMIN') NOT NULL DEFAULT 'USER' COMMENT '账号角色',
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
    genre VARCHAR(64) DEFAULT NULL COMMENT '曲风',
    cover VARCHAR(500) DEFAULT NULL COMMENT '封面地址',
    url VARCHAR(500) NOT NULL COMMENT '音频地址（统一 /uploads/music/{文件名}）',
    duration INT DEFAULT NULL COMMENT '时长（秒），空则前端显示 --',
    play_count BIGINT NOT NULL DEFAULT 0 COMMENT '播放次数，排行榜数据源',
    like_count BIGINT NOT NULL DEFAULT 0 COMMENT '喜欢次数，冗余自 song_like',
    creator_id BIGINT DEFAULT NULL COMMENT '创作者用户ID',
    audit_status ENUM('PENDING', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PENDING' COMMENT '审核状态',
    publish_status ENUM('ONLINE', 'OFFLINE') NOT NULL DEFAULT 'OFFLINE' COMMENT '上下架状态',
    moderation_status ENUM('NORMAL', 'BANNED') NOT NULL DEFAULT 'NORMAL' COMMENT '合规封禁状态',
    audit_remark VARCHAR(1000) DEFAULT NULL COMMENT '审核备注或驳回原因',
    ban_reason VARCHAR(1000) DEFAULT NULL COMMENT '违规封禁原因',
    banned_at DATETIME DEFAULT NULL COMMENT '违规封禁时间',
    banned_by BIGINT DEFAULT NULL COMMENT '执行封禁的管理员ID',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    KEY idx_song_creator_audit_created (creator_id, audit_status, create_time, id),
    KEY idx_song_audit_publish_created (audit_status, publish_status, create_time, id),
    KEY idx_song_public_visibility (audit_status, publish_status, moderation_status, create_time, id),
    KEY idx_song_moderation_banned (moderation_status, banned_at, id)
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COMMENT='歌曲表';

-- 保留审核和举报历史。用户和举报目标的引用由业务层校验。
CREATE TABLE IF NOT EXISTS creator_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '申请用户ID',
    artist_name VARCHAR(100) NOT NULL COMMENT '艺名',
    bio TEXT COMMENT '简介',
    portfolio_url VARCHAR(1024) DEFAULT NULL COMMENT '作品集链接或证明',
    status ENUM('PENDING', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
    reviewer_id BIGINT DEFAULT NULL COMMENT '审核人用户ID',
    review_remark VARCHAR(1000) DEFAULT NULL COMMENT '审核备注',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_creator_application_user_created (user_id, created_at, id),
    KEY idx_creator_application_status_created (status, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='创作者入驻申请';

CREATE TABLE IF NOT EXISTS content_report (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reporter_id BIGINT NOT NULL COMMENT '举报人用户ID',
    target_type ENUM('SONG', 'COMMENT', 'LYRIC') NOT NULL COMMENT '举报目标类型',
    target_id BIGINT NOT NULL COMMENT '举报目标ID',
    reason VARCHAR(1000) NOT NULL COMMENT '举报原因',
    target_evidence TEXT DEFAULT NULL COMMENT '提交举报时保存的内容证据',
    status ENUM('PENDING', 'RESOLVED', 'DISMISSED') NOT NULL DEFAULT 'PENDING',
    handler_id BIGINT DEFAULT NULL COMMENT '处理人用户ID',
    handle_remark VARCHAR(1000) DEFAULT NULL COMMENT '处理备注',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_content_report_reporter_created (reporter_id, created_at, id),
    KEY idx_content_report_target_created (target_type, target_id, created_at, id),
    KEY idx_content_report_status_created (status, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户举报记录';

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
    failure_reason VARCHAR(32) DEFAULT NULL,
    UNIQUE KEY uk_lyric_job_version (song_id, audio_version),
    KEY idx_lyric_job_dispatch (status, available_at, lease_until),
    CONSTRAINT fk_lyric_job_song FOREIGN KEY (song_id) REFERENCES song(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 歌词调度（与 20261224_lyric_scheduler_v2.sql 同步）。
-- 两种调度模式都记录任务状态，是否使用 RabbitMQ 由应用开关控制。
CREATE TABLE IF NOT EXISTS lyric_job_outbox (
    job_id BIGINT PRIMARY KEY,
    dispatch_after BIGINT NOT NULL COMMENT '下次允许投递的 Unix 毫秒时间',
    KEY idx_lyric_outbox_dispatch (dispatch_after, job_id),
    CONSTRAINT fk_lyric_outbox_job FOREIGN KEY (job_id) REFERENCES song_lyric_job(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌词任务调度 Outbox';

CREATE TABLE IF NOT EXISTS lyric_job_stage (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_id BIGINT NOT NULL,
    attempt INT NOT NULL,
    stage VARCHAR(32) NOT NULL,
    failure_reason VARCHAR(32) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY idx_lyric_stage_job (job_id, id),
    KEY idx_lyric_stage_failures (created_at, stage, failure_reason),
    CONSTRAINT fk_lyric_stage_job FOREIGN KEY (job_id) REFERENCES song_lyric_job(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌词任务阶段历史';

DELIMITER $$
CREATE TRIGGER IF NOT EXISTS trg_lyric_job_schedule_insert
AFTER INSERT ON song_lyric_job
FOR EACH ROW
BEGIN
    IF NEW.status = 'pending' THEN
        INSERT INTO lyric_job_outbox (job_id, dispatch_after) VALUES (NEW.id, NEW.available_at);
        INSERT INTO lyric_job_stage (job_id, attempt, stage, failure_reason)
        VALUES (NEW.id, NEW.attempts, 'QUEUED', NEW.failure_reason);
    ELSEIF NEW.status = 'running' THEN
        INSERT INTO lyric_job_outbox (job_id, dispatch_after) VALUES (NEW.id, NEW.lease_until);
        INSERT INTO lyric_job_stage (job_id, attempt, stage)
        VALUES (NEW.id, NEW.attempts, 'PREPROCESSING');
    END IF;
END$$

CREATE TRIGGER IF NOT EXISTS trg_lyric_job_schedule_update
AFTER UPDATE ON song_lyric_job
FOR EACH ROW
BEGIN
    IF NEW.status = 'pending' THEN
        IF OLD.status <> NEW.status OR OLD.available_at <> NEW.available_at THEN
            INSERT INTO lyric_job_outbox (job_id, dispatch_after) VALUES (NEW.id, NEW.available_at)
            ON DUPLICATE KEY UPDATE dispatch_after = NEW.available_at;
        END IF;
        IF OLD.status <> NEW.status THEN
            INSERT INTO lyric_job_stage (job_id, attempt, stage, failure_reason)
            VALUES (NEW.id, NEW.attempts, 'QUEUED', NEW.failure_reason);
        END IF;
    ELSEIF NEW.status = 'running' THEN
        IF OLD.status <> NEW.status OR NOT (OLD.execution_token <=> NEW.execution_token)
            OR OLD.lease_until <> NEW.lease_until THEN
            INSERT INTO lyric_job_outbox (job_id, dispatch_after) VALUES (NEW.id, NEW.lease_until)
            ON DUPLICATE KEY UPDATE dispatch_after = NEW.lease_until;
        END IF;
        IF OLD.status <> NEW.status OR NOT (OLD.execution_token <=> NEW.execution_token) THEN
            INSERT INTO lyric_job_stage (job_id, attempt, stage)
            VALUES (NEW.id, NEW.attempts, 'PREPROCESSING');
        END IF;
    ELSEIF OLD.status <> NEW.status THEN
        DELETE FROM lyric_job_outbox WHERE job_id = NEW.id;
        IF NEW.status IN ('ready', 'review', 'failed') THEN
            INSERT INTO lyric_job_stage (job_id, attempt, stage, failure_reason)
            VALUES (NEW.id, NEW.attempts,
                CASE
                    WHEN NEW.status = 'ready' AND OLD.status = 'running' THEN 'AUTO_PUBLISHED'
                    WHEN NEW.status = 'ready' THEN 'PUBLISHED'
                    WHEN NEW.status = 'review' THEN 'REVIEW'
                    ELSE 'FAILED'
                END,
                NEW.failure_reason);
        END IF;
    END IF;
END$$
DELIMITER ;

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

CREATE TABLE IF NOT EXISTS annual_listening_report (
    user_id BIGINT NOT NULL COMMENT '登录用户ID',
    report_year SMALLINT NOT NULL COMMENT '北京时间自然年',
    report_version INT NOT NULL COMMENT '统计口径及报告结构版本',
    report_json JSON DEFAULT NULL COMMENT '年度报告，事务内占位时为空',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id, report_year, report_version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户年度听歌报告快照';

CREATE TABLE IF NOT EXISTS song_play_daily_stats (
    id BIGINT NOT NULL AUTO_INCREMENT,
    stat_date DATE NOT NULL COMMENT '统计日期',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    play_count INT NOT NULL DEFAULT 0 COMMENT '有效播放次数',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_song_play_daily_stats_date_song (stat_date, song_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌曲每日有效播放汇总';

CREATE TABLE IF NOT EXISTS rank_daily_rebuild (
    stat_date DATE PRIMARY KEY,
    updated_at BIGINT DEFAULT NULL,
    attempted_at BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='日榜手工恢复状态';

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

-- 统一文件上传归属记录
CREATE TABLE IF NOT EXISTS file_upload_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    uploader_id BIGINT NOT NULL COMMENT '上传用户ID',
    bucket VARCHAR(128) NOT NULL COMMENT '对象存储桶名',
    object_key VARCHAR(512) NOT NULL COMMENT '临时上传对象键或图片对象键',
    final_object_key VARCHAR(512) DEFAULT NULL COMMENT '关联后隔离固化的正式对象键',
    file_type ENUM('AUDIO', 'COVER', 'AVATAR') NOT NULL COMMENT '文件类型',
    content_type VARCHAR(100) NOT NULL COMMENT '规范化MIME类型',
    declared_size BIGINT NOT NULL COMMENT '客户端申报大小（字节）',
    actual_size BIGINT DEFAULT NULL COMMENT '服务端statObject实测大小（字节）',
    object_etag VARCHAR(128) DEFAULT NULL COMMENT '对象ETag/版本摘要',
    status ENUM('UPLOADING', 'VERIFIED', 'BOUND', 'EXPIRED', 'CLEANED') NOT NULL DEFAULT 'UPLOADING' COMMENT '流转状态',
    bound_target_id BIGINT DEFAULT NULL COMMENT '关联业务目标ID（歌曲ID或用户ID）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL COMMENT '临时未关联对象过期时间',
    temp_cleaned_at DATETIME DEFAULT NULL COMMENT '临时对象已清理时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_upload_bucket_key (bucket, object_key),
    KEY idx_file_upload_uploader_status (uploader_id, status, created_at),
    KEY idx_file_upload_cleanup (status, expires_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='统一文件上传归属记录';

-- 内容审核与风控操作审计日志
CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    operator_id BIGINT NOT NULL COMMENT '操作人用户ID',
    operator_role VARCHAR(32) NOT NULL COMMENT '操作人角色',
    target_type ENUM('SONG', 'CONTENT_REPORT', 'CREATOR_APPLICATION', 'LYRIC') NOT NULL COMMENT '操作对象类型',
    target_id BIGINT NOT NULL COMMENT '操作对象ID',
    action VARCHAR(64) NOT NULL COMMENT '操作动作',
    before_state VARCHAR(500) DEFAULT NULL COMMENT '变更前状态快照',
    after_state VARCHAR(500) DEFAULT NULL COMMENT '变更后状态快照',
    reason VARCHAR(1000) DEFAULT NULL COMMENT '操作原因或备注',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_audit_log_target_created (target_type, target_id, created_at, id),
    KEY idx_audit_log_operator_created (operator_id, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内容审核与风控操作审计日志';

-- 歌词版本与单行纠错记录。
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

-- 示例歌曲和歌词只在首次插入示例歌曲时成对创建，避免占用已有歌曲的歌词。
-- 不内置账号，演示账号请通过注册接口创建。
START TRANSACTION;
INSERT INTO song (id, name, artist, album, url, audit_status, publish_status)
SELECT 1, '测试歌曲', '测试歌手', '测试专辑', '/uploads/music/test.mp3', 'APPROVED', 'ONLINE'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM song WHERE id = 1);

SET @demo_song_created = ROW_COUNT();

INSERT INTO song_lyric (song_id, lrc_content, source)
SELECT 1, '[00:01.00]清晨的光落在窗台\n[00:05.00]微风翻动旧书页\n[00:09.00]测试歌词轻轻唱\n[00:13.00]旋律伴着咖啡香', 'manual'
FROM DUAL
WHERE @demo_song_created = 1 AND NOT EXISTS (SELECT 1 FROM song_lyric WHERE song_id = 1);
COMMIT;
