-- 已有库执行一次。负责人属于运动项目，同项目的所有赛程共用。
ALTER TABLE sport_item ADD COLUMN responsible_coach_id BIGINT DEFAULT NULL COMMENT '项目负责人（教练账号）',
    ADD INDEX idx_item_responsible_coach (responsible_coach_id, event_id, is_deleted);
