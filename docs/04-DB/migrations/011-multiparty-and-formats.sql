-- 已有库执行一次：增加运动项目赛制枚举与多方赛程参赛名单表。
ALTER TABLE sport_item
    ADD COLUMN competition_format VARCHAR(20) DEFAULT NULL COMMENT '赛制: RANKING/MULTI_PARTY/KNOCKOUT/ROUND_ROBIN' AFTER requires_match;

CREATE TABLE IF NOT EXISTS schedule_participant (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    schedule_id BIGINT NOT NULL COMMENT '赛程ID',
    event_id BIGINT NOT NULL COMMENT '赛事ID',
    sport_item_id BIGINT NOT NULL COMMENT '运动项目ID',
    registration_id BIGINT DEFAULT NULL COMMENT '报名ID',
    user_id BIGINT NOT NULL COMMENT '参赛人或队长ID',
    lane_no INT NOT NULL DEFAULT 1 COMMENT '道次/出场序号',
    score DECIMAL(10, 2) DEFAULT NULL COMMENT '本场成绩',
    score_text VARCHAR(100) DEFAULT NULL COMMENT '成绩说明',
    ranking INT DEFAULT NULL COMMENT '本场名次',
    result_status VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/DNS/DNF/DSQ',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_schedule_user (schedule_id, user_id),
    KEY idx_sp_schedule (schedule_id),
    KEY idx_sp_item (sport_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='多方赛程参赛名单与本场成绩表';
