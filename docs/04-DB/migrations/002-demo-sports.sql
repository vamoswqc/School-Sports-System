-- 先执行 001-workflow.sql，再执行本迁移一次；原个人项目保持个人模式。
ALTER TABLE sport_item
    ADD COLUMN participation_mode VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL',
    ADD COLUMN min_team_size INT NOT NULL DEFAULT 1,
    ADD COLUMN max_team_size INT NOT NULL DEFAULT 1;
ALTER TABLE registration ADD COLUMN team_name VARCHAR(60) DEFAULT NULL;
ALTER TABLE result ADD COLUMN result_status VARCHAR(10) NOT NULL DEFAULT 'NORMAL';
CREATE TABLE registration_member (
    registration_id BIGINT NOT NULL,
    sport_item_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (registration_id, user_id),
    KEY idx_member_user (user_id, sport_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
