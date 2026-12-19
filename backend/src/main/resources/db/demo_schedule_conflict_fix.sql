-- 修复旧演示种子数据中的同场兼项冲突：按参赛者/场地/裁判冲突全局检查后错峰排程。
-- 课程已结束或进行中的历史赛程仅调整时间，不删除结果、对阵、报名或成绩。
SET NAMES utf8mb4;
START TRANSACTION;
-- 2024年篮球联赛 / 男子篮球: 2026-12-13 09:00:00 → 2026-12-13 08:00:00-10:00
UPDATE schedule SET match_date='2026-12-13', start_time='08:00:00', end_time='10:00', update_time=NOW() WHERE id=7;
-- 校园综合体能赛 / 一分钟跳绳: 2026-11-27 09:00:00 → 2026-11-27 08:00:00-10:00
UPDATE schedule SET match_date='2026-11-27', start_time='08:00:00', end_time='10:00', update_time=NOW() WHERE id=9;
-- 校园综合体能赛 / 平板支撑耐力: 2026-11-27 09:00:00 → 2026-11-27 10:00:00-12:00
UPDATE schedule SET match_date='2026-11-27', start_time='10:00:00', end_time='12:00', update_time=NOW() WHERE id=10;
-- 校园综合体能赛 / 飞盘掷远: 2026-11-27 09:00:00 → 2026-11-27 12:00:00-14:00
UPDATE schedule SET match_date='2026-11-27', start_time='12:00:00', end_time='14:00', update_time=NOW() WHERE id=11;
-- 校园综合体能赛 / 趣味投准: 2026-11-27 09:00:00 → 2026-11-27 14:00:00-16:00
UPDATE schedule SET match_date='2026-11-27', start_time='14:00:00', end_time='16:00', update_time=NOW() WHERE id=12;
-- 校园综合体能赛 / 校园定向: 2026-11-27 09:00:00 → 2026-11-27 16:00:00-18:00
UPDATE schedule SET match_date='2026-11-27', start_time='16:00:00', end_time='18:00', update_time=NOW() WHERE id=13;
-- 校园综合体能赛 / 综合体能积分: 2026-11-27 09:00:00 → 2026-11-27 18:00:00-20:00
UPDATE schedule SET match_date='2026-11-27', start_time='18:00:00', end_time='20:00', update_time=NOW() WHERE id=14;
-- 校园团体运动挑战赛 / 4×100米接力: 2026-12-01 09:00:00 → 2026-12-01 08:00:00-10:00
UPDATE schedule SET match_date='2026-12-01', start_time='08:00:00', end_time='10:00', update_time=NOW() WHERE id=15;
-- 校园团体运动挑战赛 / 羽毛球双打: 2026-12-01 09:00:00 → 2026-12-01 10:00:00-12:00
UPDATE schedule SET match_date='2026-12-01', start_time='10:00:00', end_time='12:00', update_time=NOW() WHERE id=16;
-- 校园团体运动挑战赛 / 八人拔河: 2026-12-01 09:00:00 → 2026-12-01 12:00:00-14:00
UPDATE schedule SET match_date='2026-12-01', start_time='12:00:00', end_time='14:00', update_time=NOW() WHERE id=17;
-- 校园团体运动挑战赛 / 集体长绳: 2026-12-01 09:00:00 → 2026-12-01 14:00:00-16:00
UPDATE schedule SET match_date='2026-12-01', start_time='14:00:00', end_time='16:00', update_time=NOW() WHERE id=18;
-- 水上运动与耐力挑战赛 / 50米自由泳: 2026-12-03 09:00:00 → 2026-12-03 08:00:00-10:00
UPDATE schedule SET match_date='2026-12-03', start_time='08:00:00', end_time='10:00', update_time=NOW() WHERE id=19;
-- 水上运动与耐力挑战赛 / 六人龙舟: 2026-12-03 09:00:00 → 2026-12-03 10:00:00-12:00
UPDATE schedule SET match_date='2026-12-03', start_time='10:00:00', end_time='12:00', update_time=NOW() WHERE id=20;
-- 水上运动与耐力挑战赛 / 校园耐力跑: 2026-12-03 09:00:00 → 2026-12-03 12:00:00-14:00
UPDATE schedule SET match_date='2026-12-03', start_time='12:00:00', end_time='14:00', update_time=NOW() WHERE id=21;
-- 校园羽毛球双打邀请赛 / 羽毛球双打淘汰赛: 2026-12-13 09:00:00 → 2026-12-13 10:00:00-12:00
UPDATE schedule SET match_date='2026-12-13', start_time='10:00:00', end_time='12:00', update_time=NOW() WHERE id=22;
-- 校园球类公开赛 / 羽毛球单打: 2026-12-14 09:00:00 → 2026-12-14 08:00:00-08:45
UPDATE schedule SET match_date='2026-12-14', start_time='08:00:00', end_time='08:45', update_time=NOW() WHERE id=25;
-- 校园球类公开赛 / 三人篮球: 2026-12-14 09:00:00 → 2026-12-14 10:00:00-10:45
UPDATE schedule SET match_date='2026-12-14', start_time='10:00:00', end_time='10:45', update_time=NOW() WHERE id=27;
-- 冬季田径锦标赛 / 一分钟跳绳: 2026-12-12 09:00:00 → 2026-12-12 08:00:00-08:45
UPDATE schedule SET match_date='2026-12-12', start_time='08:00:00', end_time='08:45', update_time=NOW() WHERE id=30;
-- 冬季田径锦标赛 / 平板支撑: 2026-12-13 15:00:00 → 2026-12-13 08:00:00-08:45
UPDATE schedule SET match_date='2026-12-13', start_time='08:00:00', end_time='08:45', update_time=NOW() WHERE id=31;
-- 冬季田径锦标赛 / 健美操裁判评分: 2026-12-14 09:00:00 → 2026-12-14 11:00:00-11:45
UPDATE schedule SET match_date='2026-12-14', start_time='11:00:00', end_time='11:45', update_time=NOW() WHERE id=32;
-- 冬季田径锦标赛 / 综合体能积分赛: 2026-12-14 09:00:00 → 2026-12-14 12:00:00-12:45
UPDATE schedule SET match_date='2026-12-14', start_time='12:00:00', end_time='12:45', update_time=NOW() WHERE id=33;
-- 校园球类精英赛 / 乒乓球男子单打: 2026-12-14 09:00:00 → 2026-12-14 13:00:00-13:45
UPDATE schedule SET match_date='2026-12-14', start_time='13:00:00', end_time='13:45', update_time=NOW() WHERE id=35;
-- 校园球类精英赛 / 羽毛球混合双打: 2026-12-13 15:00:00 → 2026-12-13 10:00:00-10:45
UPDATE schedule SET match_date='2026-12-13', start_time='10:00:00', end_time='10:45', update_time=NOW() WHERE id=36;
-- 校园球类精英赛 / 三人篮球决赛: 2026-12-12 09:00:00 → 2026-12-12 10:00:00-10:45
UPDATE schedule SET match_date='2026-12-12', start_time='10:00:00', end_time='10:45', update_time=NOW() WHERE id=37;
-- 秋季综合运动会 / 男子100米: 2026-12-01 10:00:00 → 2026-12-01 08:00:00-08:45
UPDATE schedule SET match_date='2026-12-01', start_time='08:00:00', end_time='08:45', update_time=NOW() WHERE id=39;
-- 秋季综合运动会 / 女子100米: 2026-12-01 10:00:00 → 2026-12-01 08:00:00-08:45
UPDATE schedule SET match_date='2026-12-01', start_time='08:00:00', end_time='08:45', update_time=NOW() WHERE id=40;
-- 秋季综合运动会 / 男子跳远: 2026-12-01 10:00:00 → 2026-12-01 09:00:00-09:45
UPDATE schedule SET match_date='2026-12-01', start_time='09:00:00', end_time='09:45', update_time=NOW() WHERE id=41;
-- 秋季综合运动会 / 女子铅球: 2026-12-01 10:00:00 → 2026-12-01 09:00:00-09:45
UPDATE schedule SET match_date='2026-12-01', start_time='09:00:00', end_time='09:45', update_time=NOW() WHERE id=42;
-- 秋季综合运动会 / 混合龙舟: 2026-12-01 10:00:00 → 2026-12-01 11:00:00-11:45
UPDATE schedule SET match_date='2026-12-01', start_time='11:00:00', end_time='11:45', update_time=NOW() WHERE id=45;
-- 秋季综合运动会 / 集体跳绳: 2026-12-01 10:00:00 → 2026-12-01 12:00:00-12:45
UPDATE schedule SET match_date='2026-12-01', start_time='12:00:00', end_time='12:45', update_time=NOW() WHERE id=46;
-- 秋季综合运动会 / 羽毛球双打: 2026-12-01 10:00:00 → 2026-12-01 13:00:00-13:45
UPDATE schedule SET match_date='2026-12-01', start_time='13:00:00', end_time='13:45', update_time=NOW() WHERE id=47;
UPDATE sport_match m JOIN schedule s ON s.id=m.schedule_id
SET m.match_time=TIMESTAMP(s.match_date,s.start_time)
WHERE s.id IN (7,9,10,11,12,13,14,15,16,17,18,19,20,21,22,25,27,30,31,32,33,35,36,37,39,40,41,42,45,46,47);
COMMIT;

-- 修复后人工复查：同一日时间重叠场次中，参赛者交集、场地、裁判冲突应为 0。
SELECT COUNT(*) AS moved_schedules FROM schedule WHERE update_time >= NOW() - INTERVAL 1 MINUTE;