-- 已有库执行一次：为赛程增加执裁裁判字段与发布状态，并将历史非体育学院/体育部项目负责人迁移至体育部/体育学院教师。
ALTER TABLE schedule
    ADD COLUMN referee_id BIGINT DEFAULT NULL COMMENT '执裁裁判教师ID（仅记录展示，非独立登录角色）' AFTER referee,
    ADD COLUMN published TINYINT NOT NULL DEFAULT 1 COMMENT '赛程是否已发布: 0-草稿 1-已发布' AFTER referee_id,
    ADD INDEX idx_schedule_referee (match_date, referee_id, status);

SET @fallback_pe_teacher = (
    SELECT u.id
    FROM sys_user u
    LEFT JOIN college c ON c.id = u.college_id
    WHERE u.role = 'TEACHER' AND u.status = 1 AND u.is_deleted = 0
      AND TRIM(COALESCE(c.name, u.department, '')) IN ('体育学院', '体育部')
    ORDER BY u.id
    LIMIT 1
);

UPDATE sport_item p
JOIN sys_user u ON u.id = p.responsible_coach_id
LEFT JOIN college c ON c.id = u.college_id
SET p.responsible_coach_id = @fallback_pe_teacher
WHERE @fallback_pe_teacher IS NOT NULL
  AND p.responsible_coach_id IS NOT NULL
  AND TRIM(COALESCE(c.name, u.department, '')) NOT IN ('体育学院', '体育部');
