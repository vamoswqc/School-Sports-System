-- 已有库执行一次。原赛事继续按校园公开赛运行。
ALTER TABLE event ADD COLUMN participation_scope VARCHAR(12) NOT NULL DEFAULT 'OPEN';
ALTER TABLE registration ADD COLUMN college VARCHAR(100) DEFAULT NULL;

CREATE TABLE IF NOT EXISTS event_college_coach (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    college VARCHAR(100) NOT NULL,
    teacher_id BIGINT NOT NULL,
    create_by BIGINT DEFAULT NULL,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_event_college (event_id, college),
    KEY idx_teacher_event (teacher_id, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
