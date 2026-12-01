CREATE TABLE IF NOT EXISTS school_record (
    result_id BIGINT NOT NULL PRIMARY KEY,
    record_kind VARCHAR(24) NOT NULL,
    achieved_on DATE NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    is_demo TINYINT NOT NULL DEFAULT 0,
    submitted_by BIGINT NOT NULL,
    reviewed_by BIGINT DEFAULT NULL,
    reviewed_at DATETIME DEFAULT NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_school_record_status (status, record_kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
