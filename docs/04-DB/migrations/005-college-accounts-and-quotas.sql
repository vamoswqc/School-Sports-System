CREATE TABLE college (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    UNIQUE KEY uk_college_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO college(name)
SELECT TRIM(department) FROM sys_user WHERE department IS NOT NULL AND TRIM(department) <> ''
UNION SELECT TRIM(college) FROM event_college_coach WHERE TRIM(college) <> ''
UNION SELECT TRIM(college) FROM registration WHERE college IS NOT NULL AND TRIM(college) <> '';

ALTER TABLE sys_user ADD COLUMN college_id BIGINT DEFAULT NULL, ADD INDEX idx_user_college (college_id);
ALTER TABLE event_college_coach ADD COLUMN college_id BIGINT DEFAULT NULL;
ALTER TABLE registration ADD COLUMN college_id BIGINT DEFAULT NULL,
    ADD INDEX idx_registration_college_quota (sport_item_id, college_id, status, is_deleted);
ALTER TABLE sport_item ADD COLUMN max_per_college INT NOT NULL DEFAULT 0;

UPDATE sys_user u JOIN college c ON c.name = TRIM(u.department) SET u.college_id = c.id, u.department = c.name;
UPDATE registration r JOIN college c ON c.name = TRIM(r.college) SET r.college_id = c.id, r.college = c.name;
UPDATE registration r JOIN sys_user u ON u.id=r.user_id JOIN event e ON e.id=r.event_id
SET r.college_id=u.college_id, r.college=u.department WHERE r.college_id IS NULL AND e.participation_scope='OPEN';
UPDATE event_college_coach a JOIN college c ON c.name = TRIM(a.college) SET a.college_id = c.id, a.college = c.name;
ALTER TABLE event_college_coach DROP INDEX uk_event_college,
    ADD UNIQUE KEY uk_event_college_id (event_id, college_id);
