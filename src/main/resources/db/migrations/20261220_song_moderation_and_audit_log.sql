-- 先选择应用数据库，再在部署新版应用前执行本脚本。
-- 为 song 表补充合规封禁字段（moderation_status / ban_reason / banned_at / banned_by），
-- 并建立 audit_log 操作审计日志表。脚本幂等，可安全重跑。

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'moderation_status'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN moderation_status ENUM(''NORMAL'', ''BANNED'') NOT NULL DEFAULT ''NORMAL'' COMMENT ''合规封禁状态'''
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'ban_reason'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN ban_reason VARCHAR(1000) DEFAULT NULL COMMENT ''违规封禁原因'''
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'banned_at'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN banned_at DATETIME DEFAULT NULL COMMENT ''违规封禁时间'''
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'song' AND column_name = 'banned_by'
    ),
    'DO 0',
    'ALTER TABLE song ADD COLUMN banned_by BIGINT DEFAULT NULL COMMENT ''执行封禁的管理员ID'''
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'song'
          AND index_name = 'idx_song_public_visibility'
    ),
    'DO 0',
    'ALTER TABLE song ADD INDEX idx_song_public_visibility (audit_status, publish_status, moderation_status, create_time, id)'
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

SET @song_moderation_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'song'
          AND index_name = 'idx_song_moderation_banned'
    ),
    'DO 0',
    'ALTER TABLE song ADD INDEX idx_song_moderation_banned (moderation_status, banned_at, id)'
);
PREPARE song_moderation_stmt FROM @song_moderation_sql;
EXECUTE song_moderation_stmt;
DEALLOCATE PREPARE song_moderation_stmt;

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
