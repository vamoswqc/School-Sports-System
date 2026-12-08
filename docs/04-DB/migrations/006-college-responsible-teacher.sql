ALTER TABLE college ADD COLUMN responsible_teacher_id BIGINT DEFAULT NULL;

-- 只接续目前在办赛事中一致且有效的负责人。有多名候选老师的学院由管理员重新指定。
UPDATE college c JOIN (
    SELECT a.college_id, MIN(a.teacher_id) AS teacher_id
    FROM event_college_coach a
    JOIN event e ON e.id=a.event_id AND e.is_deleted=0 AND e.status IN (1,2,3)
    JOIN sys_user u ON u.id=a.teacher_id AND u.college_id=a.college_id
    WHERE a.is_deleted=0 AND u.is_deleted=0 AND u.status=1 AND u.role='TEACHER'
    GROUP BY a.college_id
    HAVING COUNT(DISTINCT a.teacher_id)=1
) carried ON carried.college_id=c.id
SET c.responsible_teacher_id=carried.teacher_id;
