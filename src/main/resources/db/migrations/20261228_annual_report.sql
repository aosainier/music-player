CREATE TABLE IF NOT EXISTS annual_listening_report (
    user_id BIGINT NOT NULL COMMENT '登录用户ID',
    report_year SMALLINT NOT NULL COMMENT '北京时间自然年',
    report_version INT NOT NULL COMMENT '统计口径及报告结构版本',
    report_json JSON DEFAULT NULL COMMENT '年度报告，事务内占位时为空',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id, report_year, report_version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户年度听歌报告快照';
