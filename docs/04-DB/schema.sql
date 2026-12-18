-- ============================================================
-- 校园体育赛事管理系统 - 数据库建表脚本
-- Database: MySQL 8.0
-- Author: Winston (Architect)
-- Version: 1.0.0
-- ============================================================

-- 强制客户端使用 utf8mb4，避免中文被按 latin1 解析导致乱码
SET NAMES utf8mb4;

-- 创建数据库
CREATE DATABASE IF NOT EXISTS `sports_events` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE `sports_events`;

-- ============================================================
-- 1. 系统管理模块
-- ============================================================

-- 1.1 用户表 (sys_user)
DROP TABLE IF EXISTS college;
CREATE TABLE college (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    responsible_teacher_id BIGINT DEFAULT NULL,
    UNIQUE KEY uk_college_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username` VARCHAR(50) NOT NULL COMMENT '用户名',
    `password` VARCHAR(100) NOT NULL COMMENT '密码(BCrypt加密)',
    `real_name` VARCHAR(50) DEFAULT NULL COMMENT '真实姓名',
    `gender` TINYINT DEFAULT 0 COMMENT '性别: 0-未知 1-男 2-女',
    `phone` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `avatar` VARCHAR(255) DEFAULT NULL COMMENT '头像URL',
    `role` VARCHAR(20) NOT NULL DEFAULT 'STUDENT' COMMENT '角色: ADMIN-管理员 TEACHER-教师 STUDENT-学生',
    `student_no` VARCHAR(50) DEFAULT NULL COMMENT '学号(学生角色)',
    `department` VARCHAR(100) DEFAULT NULL COMMENT '院系',
    `college_id` BIGINT DEFAULT NULL,
    `class_name` VARCHAR(50) DEFAULT NULL COMMENT '班级',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 0-禁用 1-正常',
    `auth_version` INT NOT NULL DEFAULT 0 COMMENT '认证版本',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_student_no` (`student_no`),
    KEY `idx_role` (`role`),
    KEY `idx_department` (`department`),
    KEY `idx_user_college` (`college_id`),
    KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 1.2 字典类型表 (sys_dict_type)
DROP TABLE IF EXISTS `sys_dict_type`;
CREATE TABLE `sys_dict_type` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '字典类型ID',
    `dict_code` VARCHAR(50) NOT NULL COMMENT '字典编码',
    `dict_name` VARCHAR(100) NOT NULL COMMENT '字典名称',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 0-禁用 1-正常',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='字典类型表';

-- 1.3 字典数据表 (sys_dict_data)
DROP TABLE IF EXISTS `sys_dict_data`;
CREATE TABLE `sys_dict_data` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '字典数据ID',
    `dict_code` VARCHAR(50) NOT NULL COMMENT '字典编码',
    `item_value` VARCHAR(50) NOT NULL COMMENT '字典项值',
    `item_label` VARCHAR(100) NOT NULL COMMENT '字典项标签',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 0-禁用 1-正常',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_item` (`dict_code`, `item_value`),
    KEY `idx_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='字典数据表';

-- ============================================================
-- 2. 赛事管理模块
-- ============================================================

-- 2.1 赛事表 (event)
DROP TABLE IF EXISTS `event`;
CREATE TABLE `event` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '赛事ID',
    `event_name` VARCHAR(100) NOT NULL COMMENT '赛事名称',
    `event_type` VARCHAR(50) NOT NULL COMMENT '赛事类型(字典: event_type)',
    `participation_scope` VARCHAR(12) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN-校园公开赛 COLLEGE-学院代表赛',
    `description` TEXT DEFAULT NULL COMMENT '赛事描述',
    `cover_image` VARCHAR(255) DEFAULT NULL COMMENT '封面图片',
    `start_date` DATE NOT NULL COMMENT '开始日期',
    `end_date` DATE NOT NULL COMMENT '结束日期',
    `reg_start_date` DATE DEFAULT NULL COMMENT '报名开始日期',
    `reg_end_date` DATE DEFAULT NULL COMMENT '报名截止日期',
    `location` VARCHAR(200) DEFAULT NULL COMMENT '比赛地点',
    `organizer` VARCHAR(100) DEFAULT NULL COMMENT '主办方',
    `contact_person` VARCHAR(50) DEFAULT NULL COMMENT '联系人',
    `contact_phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-草稿 2-报名中 3-进行中 4-已结束 5-已取消',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_event_type` (`event_type`),
    KEY `idx_status` (`status`),
    KEY `idx_start_date` (`start_date`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='赛事表';

DROP TABLE IF EXISTS event_college_coach;
CREATE TABLE event_college_coach (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    college VARCHAR(100) NOT NULL,
    college_id BIGINT DEFAULT NULL,
    teacher_id BIGINT NOT NULL,
    create_by BIGINT DEFAULT NULL,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_event_college_id (event_id, college_id),
    KEY idx_teacher_event (teacher_id, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2.2 比赛项目表 (sport_item)
DROP TABLE IF EXISTS `sport_item`;
CREATE TABLE `sport_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '项目ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `item_name` VARCHAR(100) NOT NULL COMMENT '项目名称',
    `item_type` VARCHAR(50) DEFAULT NULL COMMENT '项目类型(字典: item_type)',
    `gender_limit` TINYINT DEFAULT 0 COMMENT '性别限制: 0-不限 1-仅男 2-仅女',
    `participation_mode` VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL' COMMENT 'INDIVIDUAL-个人 TEAM-团队',
    `min_team_size` INT NOT NULL DEFAULT 1,
    `max_team_size` INT NOT NULL DEFAULT 1,
    `max_participants` INT DEFAULT 0 COMMENT '最大参赛人数(0表示不限)',
    `max_per_college` INT NOT NULL DEFAULT 0,
    `responsible_coach_id` BIGINT DEFAULT NULL COMMENT '项目负责人（教练账号）',
    KEY `idx_item_responsible_coach` (`responsible_coach_id`, `event_id`, `is_deleted`),
    `current_participants` INT NOT NULL DEFAULT 0 COMMENT '当前报名人数',
    `result_type` VARCHAR(20) DEFAULT 'SCORE' COMMENT '成绩类型: TIME-时间 DISTANCE-距离 SCORE-分数',
    `requires_match` TINYINT DEFAULT NULL COMMENT '是否需要对阵，NULL沿用项目分类与计分方式',
    `competition_format` VARCHAR(20) DEFAULT NULL COMMENT '赛制: RANKING/MULTI_PARTY/KNOCKOUT/ROUND_ROBIN',
    `result_unit` VARCHAR(20) DEFAULT NULL COMMENT '成绩单位(秒/米/分)',
    `sort_rule` VARCHAR(10) DEFAULT 'DESC' COMMENT '排序规则: ASC-升序(时间) DESC-降序(分数/距离)',
    `description` TEXT DEFAULT NULL COMMENT '项目描述',
    `rules` TEXT DEFAULT NULL COMMENT '比赛规则',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 0-禁用 1-正常',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_item_type` (`item_type`),
    KEY `idx_gender_limit` (`gender_limit`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='比赛项目表';

-- ============================================================
-- 3. 报名管理模块
-- ============================================================

-- 3.1 报名表 (registration)
DROP TABLE IF EXISTS `registration`;
CREATE TABLE `registration` (
    `college` VARCHAR(100) DEFAULT NULL COMMENT '学院代表赛报名时的学院',
    `college_id` BIGINT DEFAULT NULL,
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '报名ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `sport_item_id` BIGINT NOT NULL COMMENT '项目ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID(报名人)',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-待审核 2-已通过 3-已拒绝 4-已取消',
    `team_name` VARCHAR(60) DEFAULT NULL,
    `reject_reason` VARCHAR(255) DEFAULT NULL COMMENT '拒绝原因',
    `audit_by` BIGINT DEFAULT NULL COMMENT '审核人ID',
    `audit_time` DATETIME DEFAULT NULL COMMENT '审核时间',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_item` (`user_id`, `sport_item_id`, `is_deleted`),
    KEY idx_registration_college_quota (sport_item_id, college_id, status, is_deleted),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_sport_item_id` (`sport_item_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_status` (`status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='报名表';

-- ============================================================
-- 4. 赛程管理模块
-- ============================================================

DROP TABLE IF EXISTS registration_member;
CREATE TABLE registration_member (
    registration_id BIGINT NOT NULL,
    sport_item_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (registration_id, user_id),
    KEY idx_member_user (user_id, sport_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4.1 赛程表 (schedule)
DROP TABLE IF EXISTS `schedule`;
CREATE TABLE `schedule` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '赛程ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `sport_item_id` BIGINT NOT NULL COMMENT '项目ID',
    `schedule_name` VARCHAR(100) DEFAULT NULL COMMENT '赛程名称(如: 预赛/决赛)',
    `round_no` INT DEFAULT 1 COMMENT '轮次',
    `group_no` VARCHAR(20) DEFAULT NULL COMMENT '组别(如: A组/B组)',
    `match_date` DATE NOT NULL COMMENT '比赛日期',
    `start_time` TIME NOT NULL COMMENT '开始时间',
    `end_time` TIME DEFAULT NULL COMMENT '结束时间',
    `location` VARCHAR(200) DEFAULT NULL COMMENT '比赛场地',
    `referee` VARCHAR(100) DEFAULT NULL COMMENT '执裁裁判姓名',
    `referee_id` BIGINT DEFAULT NULL COMMENT '执裁裁判教师ID（仅记录展示，非独立登录角色）',
    `published` TINYINT NOT NULL DEFAULT 1 COMMENT '赛程是否已发布: 0-草稿 1-已发布',
    `matches_published` TINYINT NOT NULL DEFAULT 0 COMMENT '本场对阵是否已公开',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-未开始 2-进行中 3-已结束 4-已取消',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_sport_item_id` (`sport_item_id`),
    KEY `idx_match_date` (`match_date`),
    KEY `idx_schedule_slot` (`match_date`, `location`, `start_time`),
    KEY `idx_schedule_referee` (`match_date`, `referee_id`, `status`),
    KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='赛程表';

DROP TABLE IF EXISTS `schedule_participant`;
CREATE TABLE `schedule_participant` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `schedule_id` BIGINT NOT NULL COMMENT '赛程ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `sport_item_id` BIGINT NOT NULL COMMENT '运动项目ID',
    `registration_id` BIGINT DEFAULT NULL COMMENT '报名ID',
    `user_id` BIGINT NOT NULL COMMENT '参赛人或队长ID',
    `lane_no` INT NOT NULL DEFAULT 1 COMMENT '道次/出场序号',
    `score` DECIMAL(10, 2) DEFAULT NULL COMMENT '本场成绩',
    `score_text` VARCHAR(100) DEFAULT NULL COMMENT '成绩说明',
    `ranking` INT DEFAULT NULL COMMENT '本场名次',
    `result_status` VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/DNS/DNF/DSQ',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_schedule_user` (`schedule_id`, `user_id`),
    KEY `idx_sp_schedule` (`schedule_id`),
    KEY `idx_sp_item` (`sport_item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='多方赛程参赛名单与本场成绩表';

-- 4.2 对阵表 (sport_match)
-- 说明：MySQL 中 match 是保留字，表名使用 sport_match
DROP TABLE IF EXISTS `sport_match`;
CREATE TABLE `sport_match` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '对阵ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `sport_item_id` BIGINT NOT NULL COMMENT '运动项目ID',
    `schedule_id` BIGINT DEFAULT NULL COMMENT '关联赛程ID',
    `round_name` VARCHAR(50) DEFAULT NULL COMMENT '轮次名称(小组赛/半决赛/决赛)',
    `round_no` INT DEFAULT 1 COMMENT '轮次序号',
    `group_no` VARCHAR(20) DEFAULT NULL COMMENT '分组',
    `player1_id` BIGINT NOT NULL COMMENT '选手/队伍1',
    `player2_id` BIGINT NOT NULL COMMENT '选手/队伍2',
    `score1` INT DEFAULT NULL COMMENT '选手1得分',
    `score2` INT DEFAULT NULL COMMENT '选手2得分',
    `winner_id` BIGINT DEFAULT NULL COMMENT '胜者ID',
    `match_time` DATETIME DEFAULT NULL COMMENT '比赛时间',
    `location` VARCHAR(200) DEFAULT NULL COMMENT '比赛地点',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-未开始 2-进行中 3-已结束 4-已取消',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_sport_item_id` (`sport_item_id`),
    KEY `idx_match_schedule` (`schedule_id`),
    KEY `idx_player1` (`player1_id`),
    KEY `idx_player2` (`player2_id`),
    KEY `idx_match_time` (`match_time`),
    KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对阵表';

-- ============================================================
-- 5. 成绩管理模块
-- ============================================================

-- 5.1 成绩表 (result)
DROP TABLE IF EXISTS `result`;
CREATE TABLE `result` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '成绩ID',
    `event_id` BIGINT NOT NULL COMMENT '赛事ID',
    `sport_item_id` BIGINT NOT NULL COMMENT '项目ID',
    `schedule_id` BIGINT DEFAULT NULL COMMENT '赛程ID',
    `registration_id` BIGINT DEFAULT NULL COMMENT '报名ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID(参赛者)',
    `score` DECIMAL(10,2) DEFAULT NULL COMMENT '成绩值',
    `score_unit` VARCHAR(20) DEFAULT NULL COMMENT '成绩单位',
    `result_status` VARCHAR(10) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/DNS/DNF/DSQ',
    `score_text` VARCHAR(50) DEFAULT NULL COMMENT '成绩文本/比分(如: 10.25秒、3:1)',
    `result_type` VARCHAR(20) DEFAULT 'TIME' COMMENT '成绩类型: TIME/DISTANCE/SCORE/WIN_LOSS',
    `is_win` TINYINT DEFAULT NULL COMMENT '胜负: 1-胜 0-负(胜负类项目)',
    `ranking` INT DEFAULT NULL COMMENT '名次',
    `points` INT DEFAULT 0 COMMENT '积分',
    `is_record` TINYINT NOT NULL DEFAULT 0 COMMENT '是否破纪录: 0-否 1-是',
    `published` TINYINT NOT NULL DEFAULT 0 COMMENT '是否公示',
    `recorder_id` BIGINT DEFAULT NULL COMMENT '录入人ID',
    `record_by` BIGINT DEFAULT NULL COMMENT '录入人ID(旧字段)',
    `record_time` DATETIME DEFAULT NULL COMMENT '录入时间',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_registration` (`registration_id`, `is_deleted`),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_sport_item_id` (`sport_item_id`),
    KEY `idx_schedule_id` (`schedule_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_ranking` (`ranking`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='成绩表';

DROP TABLE IF EXISTS result_change_log;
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

DROP TABLE IF EXISTS school_record;
CREATE TABLE school_record (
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

-- ============================================================
-- 6. 公告管理模块
-- ============================================================

-- 6.1 公告表 (news)
DROP TABLE IF EXISTS `news`;
CREATE TABLE `news` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '公告ID',
    `title` VARCHAR(200) NOT NULL COMMENT '标题',
    `news_type` VARCHAR(50) DEFAULT NULL COMMENT '公告类型(字典: news_type)',
    `content` TEXT DEFAULT NULL COMMENT '内容',
    `cover_image` VARCHAR(255) DEFAULT NULL COMMENT '封面图片',
    `event_id` BIGINT DEFAULT NULL COMMENT '关联赛事ID',
    `is_top` TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶: 0-否 1-是',
    `view_count` INT NOT NULL DEFAULT 0 COMMENT '浏览次数',
    `publish_time` DATETIME DEFAULT NULL COMMENT '发布时间',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 0-草稿 1-已发布',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除: 0-否 1-是',
    `create_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_news_type` (`news_type`),
    KEY `idx_event_id` (`event_id`),
    KEY `idx_is_top` (`is_top`),
    KEY `idx_status` (`status`),
    KEY `idx_publish_time` (`publish_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='公告表';

-- ============================================================
-- 7. 初始化数据
-- ============================================================

-- 7.1 初始化管理员账号 (密码: admin123, BCrypt加密)
INSERT INTO `sys_user` (`username`, `password`, `real_name`, `role`, `status`) VALUES
('admin', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EH', '系统管理员', 'ADMIN', 1);

-- 7.2 初始化字典类型
INSERT INTO `sys_dict_type` (`dict_code`, `dict_name`, `remark`) VALUES
('event_type', '赛事类型', '赛事类型字典'),
('event_status', '赛事状态', '赛事状态字典'),
('item_type', '项目类型', '比赛项目类型字典'),
('registration_status', '报名状态', '报名状态字典'),
('news_type', '公告类型', '公告类型字典'),
('gender', '性别', '性别字典'),
('result_type', '成绩类型', '成绩类型字典');

-- 7.3 初始化字典数据
-- 赛事类型
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('event_type', 'TRACK_FIELD', '田径运动会', 1),
('event_type', 'BASKETBALL', '篮球联赛', 2),
('event_type', 'FOOTBALL', '足球联赛', 3),
('event_type', 'BADMINTON', '羽毛球比赛', 4),
('event_type', 'TABLE_TENNIS', '乒乓球比赛', 5),
('event_type', 'SWIMMING', '游泳比赛', 6),
('event_type', 'OTHER', '其他', 99);

-- 赛事状态
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('event_status', '1', '草稿', 1),
('event_status', '2', '报名中', 2),
('event_status', '3', '进行中', 3),
('event_status', '4', '已结束', 4);

-- 项目类型
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('item_type', 'TRACK', '径赛(跑步)', 1),
('item_type', 'FIELD', '田赛(跳跃/投掷)', 2),
('item_type', 'BALL', '球类', 3),
('item_type', 'WATER', '水上项目', 4),
('item_type', 'OTHER', '其他', 99);

-- 报名状态
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('registration_status', '1', '待审核', 1),
('registration_status', '2', '已通过', 2),
('registration_status', '3', '已拒绝', 3),
('registration_status', '4', '已取消', 4);

-- 公告类型
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('news_type', 'NOTICE', '赛事通知', 1),
('news_type', 'RESULT', '成绩公告', 2),
('news_type', 'RULE', '规则说明', 3),
('news_type', 'OTHER', '其他', 99);

-- 性别
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('gender', '0', '未知', 0),
('gender', '1', '男', 1),
('gender', '2', '女', 2);

-- 成绩类型
INSERT INTO `sys_dict_data` (`dict_code`, `item_value`, `item_label`, `sort_order`) VALUES
('result_type', 'TIME', '时间', 1),
('result_type', 'DISTANCE', '距离', 2),
('result_type', 'SCORE', '分数', 3);

-- ============================================================
-- 8. 测试数据 (可选)
-- ============================================================

-- 8.1 测试用户
INSERT INTO `sys_user` (`username`, `password`, `real_name`, `gender`, `role`, `student_no`, `department`, `class_name`, `status`) VALUES
('teacher01', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EH', '张老师', 1, 'TEACHER', NULL, '体育部', NULL, 1),
('student01', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EH', '李明', 1, 'STUDENT', '2021001001', '计算机学院', '计算机2101班', 1),
('student02', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EH', '王芳', 2, 'STUDENT', '2021001002', '计算机学院', '计算机2101班', 1),
('student03', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EH', '张伟', 1, 'STUDENT', '2021002001', '电子学院', '电子2101班', 1);

-- 8.2 测试赛事
INSERT INTO `event` (`event_name`, `event_type`, `description`, `start_date`, `end_date`, `reg_start_date`, `reg_end_date`, `location`, `organizer`, `contact_person`, `status`, `create_by`) VALUES
('2024年春季运动会', 'TRACK_FIELD', '一年一度的春季田径运动会，欢迎全校师生参加！', '2024-04-15', '2024-04-17', '2024-03-01', '2024-04-10', '校田径场', '体育部', '张老师', 2, 1);

-- 8.3 测试项目
INSERT INTO `sport_item` (`event_id`, `item_name`, `item_type`, `gender_limit`, `max_participants`, `result_type`, `result_unit`, `sort_rule`, `sort_order`) VALUES
(1, '男子100米', 'TRACK', 1, 50, 'TIME', '秒', 'ASC', 1),
(1, '女子100米', 'TRACK', 2, 50, 'TIME', '秒', 'ASC', 2),
(1, '男子跳远', 'FIELD', 1, 30, 'DISTANCE', '米', 'DESC', 3),
(1, '女子跳远', 'FIELD', 2, 30, 'DISTANCE', '米', 'DESC', 4),
(1, '男子铅球', 'FIELD', 1, 30, 'DISTANCE', '米', 'DESC', 5);

-- ============================================================
INSERT IGNORE INTO college(name) SELECT DISTINCT TRIM(department) FROM sys_user
WHERE department IS NOT NULL AND TRIM(department) <> '';
UPDATE sys_user u JOIN college c ON c.name=TRIM(u.department) SET u.college_id=c.id;

-- END OF SCRIPT
-- ============================================================
