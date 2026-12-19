package com.sports.modules.sportitem.service;

import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Project assignments are read from the database on every request, including after reassignment. */
@Component
@RequiredArgsConstructor
public class ProjectCoachAccess {
    private final JdbcTemplate jdbc;

    private static final String SPORTS_TEACHER_FROM = """
            FROM sys_user u LEFT JOIN college c ON c.id=u.college_id
            WHERE u.role='TEACHER' AND u.status=1 AND u.is_deleted=0
              AND TRIM(COALESCE(c.name, u.department, '')) IN ('体育学院', '体育部')
            """;

    public record Coach(Long id, String name, String username, String college) {}
    public record Project(Long id, Long eventId, String eventName, String name, String scoreType, String scoreUnit,
                          String participationMode, String competitionFormat,
                          int eventStatus, java.time.LocalDate endDate) {}
    public record AssignedProject(Long id, Long eventId, String eventName, String name,
                                  String scoreType, String scoreUnit, String participationMode,
                                  String competitionFormat, int eventStatus, String participationScope,
                                  int approvedCount, int resultCount, int publishedCount) {}
    public record Participant(Long userId, String realName, String studentNo, String teamName) {}

    public List<Coach> coaches() {
        return jdbc.query("""
                SELECT u.id, COALESCE(NULLIF(u.real_name,''),u.username) AS name, u.username,
                       COALESCE(c.name, u.department) AS college
                """ + SPORTS_TEACHER_FROM + " ORDER BY u.real_name,u.id",
                (rs, row) -> new Coach(rs.getLong("id"), rs.getString("name"),
                        rs.getString("username"), rs.getString("college")));
    }

    public String requireSportsTeacher(Long teacherId) {
        if (teacherId == null) {
            throw new BusinessException("请选择体育学院或体育部已启用的教师账号");
        }
        return jdbc.queryForList("""
                SELECT COALESCE(NULLIF(u.real_name,''),u.username)
                """ + SPORTS_TEACHER_FROM + " AND u.id=?", String.class, teacherId)
                .stream().findFirst()
                .orElseThrow(() -> new BusinessException("请选择体育学院或体育部已启用的教师账号"));
    }

    public int assignedProjectCount(Long coachId) {
        if (coachId == null) return 0;
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.responsible_coach_id=? AND p.is_deleted=0 AND e.status IN (2,3,4)
                """, Long.class, coachId);
        return count == null ? 0 : count.intValue();
    }

    public List<Long> assignedProjectIds(Long userId) {
        return jdbc.queryForList("SELECT id FROM sport_item WHERE responsible_coach_id=? AND is_deleted=0", Long.class, userId);
    }

    private static final String HISTORICAL_RECORD_FILTER = """
            (EXISTS (SELECT 1 FROM result r WHERE r.sport_item_id = p.id AND r.is_deleted = 0 AND r.recorder_id = ?)
             OR EXISTS (SELECT 1 FROM result_change_log l JOIN result r ON r.id = l.result_id
                        WHERE r.sport_item_id = p.id AND r.is_deleted = 0 AND l.operator_id = ?))
            """;

    private static final String TEACHER_PROJECT_SCOPE = "((p.responsible_coach_id = ? AND p.status = 1) OR "
            + HISTORICAL_RECORD_FILTER + ")";

    public List<AssignedProject> assignedProjects(Long coachId) {
        if (coachId == null) return List.of();
        return queryAssignedProjects("WHERE p.responsible_coach_id = ? AND p.is_deleted = 0 AND e.status IN (2, 3, 4)", coachId);
    }

    public List<AssignedProject> historicalProjects(Long coachId) {
        if (coachId == null) return List.of();
        return queryAssignedProjects(
                "WHERE (p.responsible_coach_id IS NULL OR p.responsible_coach_id <> ?) "
                        + "AND p.is_deleted = 0 AND e.status IN (2, 3, 4) AND " + HISTORICAL_RECORD_FILTER,
                coachId, coachId, coachId);
    }

    private List<AssignedProject> queryAssignedProjects(String whereClause, Object... args) {
        return jdbc.query("""
                SELECT p.id, p.event_id, e.event_name, p.item_name, p.result_type, p.result_unit,
                       p.participation_mode, p.competition_format, e.status, e.participation_scope,
                       (SELECT COUNT(*) FROM registration r
                        WHERE r.sport_item_id = p.id AND r.status = 2 AND r.is_deleted = 0) AS approved_count,
                       (SELECT COUNT(*) FROM result res
                        WHERE res.sport_item_id = p.id AND res.is_deleted = 0) AS result_count,
                       (SELECT COUNT(*) FROM result res
                        WHERE res.sport_item_id = p.id AND res.published = 1 AND res.is_deleted = 0) AS published_count
                FROM sport_item p
                JOIN event e ON e.id = p.event_id AND e.is_deleted = 0
                """ + whereClause + " ORDER BY FIELD(e.status, 3, 2, 4), e.start_date DESC, p.id", (rs, row) -> new AssignedProject(
                rs.getLong("id"), rs.getLong("event_id"), rs.getString("event_name"),
                rs.getString("item_name"), rs.getString("result_type"), rs.getString("result_unit"),
                rs.getString("participation_mode"), rs.getString("competition_format"),
                rs.getInt("status"), rs.getString("participation_scope"), rs.getInt("approved_count"),
                rs.getInt("result_count"), rs.getInt("published_count")), args);
    }

    public List<Long> managedOrHistoricalProjectIds(Long coachId) {
        if (coachId == null) return List.of();
        return jdbc.queryForList("""
                SELECT DISTINCT p.id
                FROM sport_item p
                JOIN event e ON e.id = p.event_id AND e.is_deleted = 0
                WHERE p.is_deleted = 0 AND e.status IN (2, 3, 4) AND\s""" + TEACHER_PROJECT_SCOPE,
                Long.class, coachId, coachId, coachId);
    }

    public List<Long> assignedEventIds() {
        return jdbc.queryForList("""
                SELECT DISTINCT p.event_id
                FROM sport_item p
                JOIN event e ON e.id = p.event_id AND e.is_deleted = 0
                WHERE p.responsible_coach_id = ? AND p.is_deleted = 0 AND p.status = 1 AND e.status IN (2, 3, 4)
                """, Long.class, SecurityUtils.getUserId());
    }

    public Map<Long, String> coachNames(Collection<Long> coachIds) {
        List<Long> ids = coachIds == null ? List.of() : coachIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        return jdbc.query("""
                SELECT id, COALESCE(NULLIF(real_name,''),username) AS name
                FROM sys_user WHERE id IN (%s)
                """.formatted(placeholders), rs -> {
            Map<Long, String> names = new HashMap<>();
            while (rs.next()) {
                names.put(rs.getLong("id"), rs.getString("name"));
            }
            return names;
        }, ids.toArray());
    }

    public void requireAssigned(Long itemId) {
        if (SecurityUtils.isEventOrganizer()) return;
        if (!SecurityUtils.isTeacher() || itemId == null || jdbc.queryForObject("""
                SELECT COUNT(*) FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.id=? AND p.responsible_coach_id=? AND p.is_deleted=0 AND e.status IN (2,3,4)
                """, Long.class, itemId, SecurityUtils.getUserId()) == 0) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能操作本人负责项目的赛务与成绩，请联系赛事组织者指派项目负责人");
        }
    }

    /** Caller holds the event lock; assignment commits within the current transaction. */
    public void assign(Long itemId, Long coachId) {
        if (!SecurityUtils.isEventOrganizer()) throw new BusinessException(ResultCode.FORBIDDEN);
        if (coachId != null && jdbc.queryForObject("""
                SELECT COUNT(*)
                """ + SPORTS_TEACHER_FROM + " AND u.id=?", Long.class, coachId) == 0) {
            throw new BusinessException("请选择体育学院或体育部已启用的教师账号作为项目负责人");
        }
        jdbc.update("UPDATE sport_item SET responsible_coach_id=? WHERE id=? AND is_deleted=0", coachId, itemId);
    }

    public String coachName(Long coachId) {
        if (coachId == null) return null;
        return jdbc.queryForList("SELECT COALESCE(NULLIF(real_name,''),username) FROM sys_user WHERE id=?",
                String.class, coachId).stream().findFirst().orElse("教师账号已移除");
    }

    public List<Project> projects() {
        String baseQuery = """
                SELECT p.id,p.event_id,e.event_name,p.item_name,p.result_type,p.result_unit,
                       p.participation_mode,p.competition_format,e.status,e.end_date
                FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.is_deleted=0
                """;
        if (SecurityUtils.isTeacher()) {
            Long userId = SecurityUtils.getUserId();
            return jdbc.query(baseQuery + " AND e.status IN (2, 3, 4) AND " + TEACHER_PROJECT_SCOPE
                            + " ORDER BY e.start_date DESC,e.id,p.id",
                    (rs, row) -> mapProject(rs), userId, userId, userId);
        }
        String visibilityFilter = SecurityUtils.isAdmin() ? "" : " AND e.status IN (2, 3, 4) AND p.status = 1";
        return jdbc.query(baseQuery + visibilityFilter + " ORDER BY e.start_date DESC,e.id,p.id",
                (rs, row) -> mapProject(rs));
    }

    private Project mapProject(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Project(
                rs.getLong("id"), rs.getLong("event_id"), rs.getString("event_name"),
                rs.getString("item_name"), rs.getString("result_type"), rs.getString("result_unit"),
                rs.getString("participation_mode"), rs.getString("competition_format"),
                rs.getInt("status"), rs.getObject("end_date", java.time.LocalDate.class));
    }

    public List<Participant> participants(Long itemId) {
        if (!SecurityUtils.isStaff()) throw new BusinessException(ResultCode.FORBIDDEN);
        return jdbc.query("""
                SELECT r.user_id,COALESCE(NULLIF(u.real_name,''),u.username) AS name,u.student_no,r.team_name
                FROM registration r JOIN sys_user u ON u.id=r.user_id AND u.is_deleted=0
                WHERE r.sport_item_id=? AND r.status=2 AND r.is_deleted=0 ORDER BY r.id
                """, (rs, row) -> new Participant(rs.getLong("user_id"), rs.getString("name"),
                rs.getString("student_no"), rs.getString("team_name")), itemId);
    }
}
