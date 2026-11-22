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
