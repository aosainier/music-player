-- 先选择应用数据库，再在部署新版应用前执行本脚本。
-- 迁移期间暂停歌曲写入。首次补列为已有歌曲保留审核通过、上架状态。
-- 重跑只补缺失结构并设置新记录的默认值，保留已有角色和审核决定。

SET @music_moderation_sql = CASE
    WHEN EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'user' AND column_name = 'role'
          AND CAST(column_type AS BINARY) = 'enum(''USER'',''CREATOR'',''ADMIN'')'
          AND is_nullable = 'NO' AND CAST(column_default AS BINARY) = 'USER'
    ) THEN 'DO 0'
    WHEN EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'user' AND column_name = 'role'
    ) THEN 'ALTER TABLE `user` MODIFY COLUMN `role` ENUM(''USER'', ''CREATOR'', ''ADMIN'') NOT NULL DEFAULT ''USER'' COMMENT ''账号角色'''
    ELSE 'ALTER TABLE `user` ADD COLUMN `role` ENUM(''USER'', ''CREATOR'', ''ADMIN'') NOT NULL DEFAULT ''USER'' COMMENT ''账号角色'''
END;
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;


SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'creator_id'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN creator_id BIGINT DEFAULT NULL COMMENT ''创作者用户ID'''
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;


SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'audit_status'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN audit_status ENUM(''PENDING'', ''APPROVED'', ''REJECTED'') NOT NULL DEFAULT ''APPROVED'' COMMENT ''审核状态'''
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;


SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'publish_status'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN publish_status ENUM(''ONLINE'', ''OFFLINE'') NOT NULL DEFAULT ''ONLINE'' COMMENT ''上下架状态'''
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;


SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'audit_remark'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN audit_remark VARCHAR(1000) DEFAULT NULL COMMENT ''审核备注或驳回原因'''
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;


-- 只修改默认值，已有歌曲及审核决定不受影响。
ALTER TABLE song
    ALTER COLUMN audit_status SET DEFAULT 'PENDING',
    ALTER COLUMN publish_status SET DEFAULT 'OFFLINE';

SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'song'
          AND index_name = 'idx_song_creator_audit_created'
    ),
    'DO 0',
    'ALTER TABLE song ADD INDEX idx_song_creator_audit_created (creator_id, audit_status, create_time, id)'
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;

SET @music_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'song'
          AND index_name = 'idx_song_audit_publish_created'
    ),
    'DO 0',
    'ALTER TABLE song ADD INDEX idx_song_audit_publish_created (audit_status, publish_status, create_time, id)'
);
PREPARE music_moderation_stmt FROM @music_moderation_sql;
EXECUTE music_moderation_stmt;
DEALLOCATE PREPARE music_moderation_stmt;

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
