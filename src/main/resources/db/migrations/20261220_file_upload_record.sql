-- 先选择应用数据库，再在部署新版应用前执行本脚本。
-- 创建统一文件上传归属记录表，追踪上传中 -> 已校验 -> 已关联 -> 已过期/已清理状态流转。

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
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_upload_bucket_key (bucket, object_key),
    KEY idx_file_upload_uploader_status (uploader_id, status, created_at),
    KEY idx_file_upload_cleanup (status, expires_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='统一文件上传归属记录';
