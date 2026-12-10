package com.sports.modules.sportitem.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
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

    public record Coach(Long id, String name, String username, String college) {}
    public record Project(Long id, Long eventId, String eventName, String name, String scoreType, String scoreUnit,
                          int eventStatus, java.time.LocalDate endDate) {}
    public record Participant(Long userId, String realName, String studentNo, String teamName) {}

    public List<Coach> coaches() {
        return jdbc.query("""
                SELECT id, COALESCE(NULLIF(real_name,''),username) AS name, username, department
                FROM sys_user WHERE role='TEACHER' AND status=1 AND is_deleted=0 ORDER BY real_name,id
                """, (rs, row) -> new Coach(rs.getLong("id"), rs.getString("name"),
                rs.getString("username"), rs.getString("department")));
    }

    public int assignedProjectCount(Long coachId) {
        if (coachId == null) return 0;
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.responsible_coach_id=? AND p.is_deleted=0 AND e.status IN (2,3,4)
                """, Long.class, coachId);
        return count == null ? 0 : count.intValue();
    }

    public List<Long> assignedEventIds() {
        return jdbc.queryForList("SELECT DISTINCT event_id FROM sport_item WHERE responsible_coach_id=? AND is_deleted=0",
                Long.class, SecurityUtils.getUserId());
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

    public <T> void restrict(LambdaQueryWrapper<T> query, SFunction<T, Long> itemId) {
        if (SecurityUtils.isTeacher()) {
            query.inSql(itemId, "SELECT id FROM sport_item WHERE is_deleted=0 AND responsible_coach_id="
                    + SecurityUtils.getUserId());
        }
    }

    public void requireAssigned(Long itemId) {
        if (SecurityUtils.isEventOrganizer()) return;
        if (!SecurityUtils.isTeacher() || itemId == null || jdbc.queryForObject("""
                SELECT COUNT(*) FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.id=? AND p.responsible_coach_id=? AND p.is_deleted=0 AND e.status IN (2,3,4)
                """, Long.class, itemId, SecurityUtils.getUserId()) == 0) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能操作本人负责项目的赛务与成绩，请联系赛事组织者指派项目裁判");
        }
    }

    /** Caller holds the event lock; assignment commits within the current transaction. */
    public void assign(Long itemId, Long coachId) {
        if (!SecurityUtils.isEventOrganizer()) throw new BusinessException(ResultCode.FORBIDDEN);
        if (coachId != null && jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_user WHERE id=? AND role='TEACHER' AND status=1 AND is_deleted=0
                """, Long.class, coachId) == 0) {
            throw new BusinessException("请选择已启用的教师账号作为项目裁判");
        }
        jdbc.update("UPDATE sport_item SET responsible_coach_id=? WHERE id=? AND is_deleted=0", coachId, itemId);
    }

    public String coachName(Long coachId) {
        if (coachId == null) return null;
        return jdbc.queryForList("SELECT COALESCE(NULLIF(real_name,''),username) FROM sys_user WHERE id=?",
                String.class, coachId).stream().findFirst().orElse("教师账号已移除");
    }

    public List<Project> projects() {
        boolean coach = SecurityUtils.isTeacher();
        String filter = coach ? " AND p.responsible_coach_id=? AND e.status IN (2,3,4)" : "";
        Object[] args = coach ? new Object[]{SecurityUtils.getUserId()} : new Object[0];
        return jdbc.query("""
                SELECT p.id,p.event_id,e.event_name,p.item_name,p.result_type,p.result_unit,e.status,e.end_date
                FROM sport_item p JOIN event e ON e.id=p.event_id AND e.is_deleted=0
                WHERE p.is_deleted=0
                """ + filter + " ORDER BY e.start_date DESC,e.id,p.id", (rs, row) -> new Project(
                rs.getLong("id"), rs.getLong("event_id"), rs.getString("event_name"),
                rs.getString("item_name"), rs.getString("result_type"), rs.getString("result_unit"),
                rs.getInt("status"), rs.getObject("end_date", java.time.LocalDate.class)), args);
    }

    public List<Participant> participants(Long itemId) {
        requireAssigned(itemId);
        return jdbc.query("""
                SELECT r.user_id,COALESCE(NULLIF(u.real_name,''),u.username) AS name,u.student_no,r.team_name
                FROM registration r JOIN sys_user u ON u.id=r.user_id AND u.is_deleted=0
                WHERE r.sport_item_id=? AND r.status=2 AND r.is_deleted=0 ORDER BY r.id
                """, (rs, row) -> new Participant(rs.getLong("user_id"), rs.getString("name"),
                rs.getString("student_no"), rs.getString("team_name")), itemId);
    }
}
