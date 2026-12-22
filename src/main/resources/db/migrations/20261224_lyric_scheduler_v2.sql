-- 在停止歌词调度的维护窗口内，选定已应用 20261222_admin_operations.sql 的业务库，
-- 使用 mysql 客户端执行此脚本。应用写任务时，由 InnoDB 在同一事务中同步 Outbox 与阶段记录。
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

DROP TRIGGER IF EXISTS trg_lyric_job_schedule_insert;
DROP TRIGGER IF EXISTS trg_lyric_job_schedule_update;

DELIMITER $$
CREATE TRIGGER trg_lyric_job_schedule_insert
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

CREATE TRIGGER trg_lyric_job_schedule_update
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

-- 补齐已存在的待运行任务。重跑迁移时保留 Publisher 已预约的投递时间。
INSERT INTO lyric_job_outbox (job_id, dispatch_after)
SELECT id, CASE WHEN status = 'running' THEN lease_until ELSE available_at END
FROM song_lyric_job
WHERE status IN ('pending', 'running')
ON DUPLICATE KEY UPDATE dispatch_after = lyric_job_outbox.dispatch_after;
