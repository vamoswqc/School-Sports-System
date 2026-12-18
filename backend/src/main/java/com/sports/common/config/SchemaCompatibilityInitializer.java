package com.sports.common.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Ensures incremental schema columns, indexes, and tables from migrations 010/011
 * exist at startup on pre-existing MySQL instances.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaCompatibilityInitializer implements ApplicationRunner {

    private static final String ADD_REFEREE_ID_COLUMN_SQL = """
            ALTER TABLE schedule
            ADD COLUMN referee_id BIGINT DEFAULT NULL COMMENT '执裁裁判教师ID（仅记录展示，非独立登录角色）' AFTER referee
            """;

    private static final String ADD_PUBLISHED_COLUMN_SQL = """
            ALTER TABLE schedule
            ADD COLUMN published TINYINT NOT NULL DEFAULT 1 COMMENT '赛程是否已发布: 0-草稿 1-已发布' AFTER referee_id
            """;

    private static final String ADD_REFEREE_INDEX_SQL = """
            ALTER TABLE schedule
            ADD INDEX idx_schedule_referee (match_date, referee_id, status)
            """;

    private static final String ADD_COMPETITION_FORMAT_COLUMN_SQL = """
            ALTER TABLE sport_item
            ADD COLUMN competition_format VARCHAR(20) DEFAULT NULL COMMENT '赛制: RANKING/MULTI_PARTY/KNOCKOUT/ROUND_ROBIN' AFTER requires_match
            """;

    private static final String CREATE_SCHEDULE_PARTICIPANT_TABLE_SQL = """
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
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='多方赛程参赛名单与本场成绩表'
            """;

    private static final String FIND_FALLBACK_PE_TEACHER_SQL = """
            SELECT u.id
            FROM sys_user u
            LEFT JOIN college c ON c.id = u.college_id
            WHERE u.role = 'TEACHER' AND u.status = 1 AND u.is_deleted = 0
              AND TRIM(COALESCE(c.name, u.department, '')) IN ('体育学院', '体育部')
            ORDER BY u.id
            LIMIT 1
            """;

    private static final String MIGRATE_NON_PE_COACH_SQL = """
            UPDATE sport_item p
            JOIN sys_user u ON u.id = p.responsible_coach_id
            LEFT JOIN college c ON c.id = u.college_id
            SET p.responsible_coach_id = ?
            WHERE p.responsible_coach_id IS NOT NULL
              AND TRIM(COALESCE(c.name, u.department, '')) NOT IN ('体育学院', '体育部')
            """;

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        ensureSchema();
    }

    void ensureSchema() {
        boolean changed = false;

        if (jdbcTemplate.queryForList("SHOW COLUMNS FROM schedule LIKE 'referee_id'").isEmpty()) {
            jdbcTemplate.execute(ADD_REFEREE_ID_COLUMN_SQL);
            log.info("已补齐数据表字段: schedule.referee_id");
            changed = true;
        }
        if (jdbcTemplate.queryForList("SHOW COLUMNS FROM schedule LIKE 'published'").isEmpty()) {
            jdbcTemplate.execute(ADD_PUBLISHED_COLUMN_SQL);
            log.info("已补齐数据表字段: schedule.published");
            changed = true;
        }
        if (jdbcTemplate.queryForList("SHOW INDEX FROM schedule WHERE Key_name = 'idx_schedule_referee'").isEmpty()) {
            jdbcTemplate.execute(ADD_REFEREE_INDEX_SQL);
            log.info("已补齐数据表索引: schedule.idx_schedule_referee");
            changed = true;
        }
        if (jdbcTemplate.queryForList("SHOW COLUMNS FROM sport_item LIKE 'competition_format'").isEmpty()) {
            jdbcTemplate.execute(ADD_COMPETITION_FORMAT_COLUMN_SQL);
            log.info("已补齐数据表字段: sport_item.competition_format");
            changed = true;
        }
        if (jdbcTemplate.queryForList("SHOW TABLES LIKE 'schedule_participant'").isEmpty()) {
            jdbcTemplate.execute(CREATE_SCHEDULE_PARTICIPANT_TABLE_SQL);
            log.info("已创建数据表: schedule_participant");
            changed = true;
        }

        List<Long> peTeachers = jdbcTemplate.queryForList(FIND_FALLBACK_PE_TEACHER_SQL, Long.class);
        if (!peTeachers.isEmpty() && peTeachers.get(0) != null) {
            int updated = jdbcTemplate.update(MIGRATE_NON_PE_COACH_SQL, peTeachers.get(0));
            if (updated > 0) {
                log.info("已迁移 {} 条历史非体育学院/体育部项目负责人至体育教师账号 id={}", updated, peTeachers.get(0));
                changed = true;
            }
        }

        if (!changed) {
            log.debug("数据库结构兼容性检查完成，无需迁移");
        }
    }
}
