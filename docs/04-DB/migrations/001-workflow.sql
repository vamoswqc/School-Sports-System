-- 原有数据库只执行一次。全新环境直接使用 schema.sql 和 data.sql。
ALTER TABLE sys_user ADD COLUMN auth_version INT NOT NULL DEFAULT 0;
ALTER TABLE schedule ADD INDEX idx_schedule_slot (match_date, location, start_time);
ALTER TABLE sport_match ADD COLUMN schedule_id BIGINT DEFAULT NULL, ADD INDEX idx_match_schedule (schedule_id);
-- 老成绩在升级前已对学生可见，迁移保留可见性；新录入的成绩默认不公示。
ALTER TABLE result ADD COLUMN published TINYINT NOT NULL DEFAULT 1;
ALTER TABLE result ALTER COLUMN published SET DEFAULT 0;
CREATE TABLE IF NOT EXISTS result_change_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    result_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    operation VARCHAR(20) NOT NULL,
    before_value JSON DEFAULT NULL,
    after_value JSON DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_result_change_result (result_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
