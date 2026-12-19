-- 数据一致性修复：已结束赛事的项目必须有负责人；报名人数缓存与报名状态保持一致
-- 可重复执行，不修改其他业务字段。
START TRANSACTION;

UPDATE sport_item p
JOIN event e ON e.id = p.event_id
SET p.responsible_coach_id = CASE e.id
    WHEN 1 THEN 97 WHEN 2 THEN 39 WHEN 4 THEN 39 WHEN 6 THEN 3
    WHEN 7 THEN 2 WHEN 8 THEN 37 WHEN 10 THEN 39 WHEN 20 THEN 2 WHEN 29 THEN 37
    ELSE p.responsible_coach_id END
WHERE p.is_deleted = 0 AND e.is_deleted = 0 AND e.status = 4 AND p.responsible_coach_id IS NULL;

UPDATE sport_item p
SET p.current_participants = (
    SELECT COUNT(*) FROM registration r
    WHERE r.sport_item_id = p.id AND r.is_deleted = 0 AND r.status IN (1, 2)
)
WHERE p.is_deleted = 0
  AND p.current_participants <> (
    SELECT COUNT(*) FROM registration r
    WHERE r.sport_item_id = p.id AND r.is_deleted = 0 AND r.status IN (1, 2)
  );

COMMIT;

SELECT 'ended_items_without_coach' AS check_name, COUNT(*) AS remaining
FROM sport_item p JOIN event e ON e.id = p.event_id
WHERE p.is_deleted = 0 AND e.is_deleted = 0 AND e.status = 4 AND p.responsible_coach_id IS NULL
UNION ALL
SELECT 'participant_count_mismatch', COUNT(*)
FROM sport_item p
WHERE p.is_deleted = 0
  AND p.current_participants <> (
    SELECT COUNT(*) FROM registration r
    WHERE r.sport_item_id = p.id AND r.is_deleted = 0 AND r.status IN (1, 2)
  );
