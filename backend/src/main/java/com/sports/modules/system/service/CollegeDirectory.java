package com.sports.modules.system.service;

import com.sports.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CollegeDirectory {
    public record Entry(Long id, String name) {}
    public record TeacherAccount(Long id, String realName, String workNumber, boolean active) {}
    public record ManagedEntry(Long id, String name, TeacherAccount responsibleTeacher) {}

    public static final String ACTIVE_RESPONSIBLE = """
            FROM college academy JOIN sys_user teacher ON teacher.id=academy.responsible_teacher_id
            WHERE teacher.college_id=academy.id AND teacher.role='TEACHER' AND teacher.status=1 AND teacher.is_deleted=0
            """;

    private final JdbcTemplate jdbc;

    public List<Entry> list() {
        return jdbc.query("SELECT id, name FROM college ORDER BY name, id",
                (row, index) -> new Entry(row.getLong("id"), row.getString("name")));
    }

    public List<ManagedEntry> listForManagement() {
        return jdbc.query("""
                SELECT c.id, c.name, t.id AS teacher_id, t.real_name, t.student_no, t.status
                FROM college c LEFT JOIN sys_user t ON t.id=c.responsible_teacher_id
                    AND t.college_id=c.id AND t.role='TEACHER' AND t.is_deleted=0
                ORDER BY c.name, c.id
                """, (row, index) -> new ManagedEntry(row.getLong("id"), row.getString("name"),
                row.getObject("teacher_id") == null ? null : teacherAccount(row)));
    }

    public List<TeacherAccount> eligibleTeachers(Long collegeId) {
        return jdbc.query("""
                SELECT id AS teacher_id, real_name, student_no, status
                FROM sys_user
                WHERE college_id=? AND role='TEACHER' AND status=1 AND is_deleted=0
                ORDER BY real_name, id
                """, (row, index) -> teacherAccount(row), collegeId);
    }

    private TeacherAccount teacherAccount(ResultSet row) throws SQLException {
        return new TeacherAccount(row.getLong("teacher_id"), row.getString("real_name"),
                row.getString("student_no"), row.getInt("status") == 1);
    }

    public Entry require(Long id, String name) {
        if (id == null && !StringUtils.hasText(name)) throw new BusinessException("请选择学院");
        return jdbc.query("SELECT id, name FROM college WHERE " + (id == null ? "name = ?" : "id = ?"),
                (row, index) -> new Entry(row.getLong("id"), row.getString("name")), id == null ? name.trim() : id)
                .stream().findFirst().orElseThrow(() -> new BusinessException("所选学院不存在"));
    }

    public void create(String name) {
        try {
            jdbc.update("INSERT INTO college(name) VALUES (?)", name.trim());
        } catch (DuplicateKeyException ex) {
            throw new BusinessException("学院名称已存在");
        }
    }

    public boolean hasActiveResponsibleTeacher() {
        return !jdbc.queryForList("SELECT academy.id " + ACTIVE_RESPONSIBLE + " LIMIT 1", Long.class).isEmpty();
    }

    public boolean hasActiveResponsibleTeacher(Long collegeId) {
        return collegeId != null && !jdbc.queryForList("SELECT academy.id " + ACTIVE_RESPONSIBLE
                + " AND academy.id=?", Long.class, collegeId).isEmpty();
    }

    public boolean isResponsibleTeacher(Long userId, Long collegeId, boolean lock) {
        return collegeId != null && !jdbc.queryForList("SELECT academy.id " + ACTIVE_RESPONSIBLE
                + " AND academy.id=? AND teacher.id=?" + (lock ? " FOR SHARE" : ""),
                Long.class, collegeId, userId).isEmpty();
    }

    public boolean hasHistoricalCollegeReviews(Long userId) {
        if (userId == null) return false;
        return !jdbc.queryForList("""
                SELECT r.id
                FROM registration r
                JOIN event e ON e.id = r.event_id AND e.is_deleted = 0
                WHERE r.audit_by = ? AND r.is_deleted = 0
                  AND e.participation_scope = 'COLLEGE' AND e.status IN (2, 3, 4)
                LIMIT 1
                """, Long.class, userId).isEmpty();
    }

    public void assignResponsibleTeacher(Long collegeId, Long teacherId) {
        int updated = jdbc.update("""
                UPDATE college c JOIN sys_user u ON u.id=? AND u.college_id=c.id
                SET c.responsible_teacher_id=u.id
                WHERE c.id=? AND u.role='TEACHER' AND u.status=1 AND u.is_deleted=0
                """, teacherId, collegeId);
        if (updated == 0 && !isResponsibleTeacher(teacherId, collegeId, false)) {
            throw new BusinessException("请选择该学院已启用的教练账号");
        }
    }

    public void clearResponsibleTeacher(Long collegeId, Long teacherId) {
        jdbc.update("UPDATE college SET responsible_teacher_id=NULL WHERE id=? AND responsible_teacher_id=?",
                collegeId, teacherId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rename(Long id, String name) {
        String previous = jdbc.query("SELECT name FROM college WHERE id=? FOR UPDATE",
                (row, index) -> row.getString(1), id).stream().findFirst()
                .orElseThrow(() -> new BusinessException("所选学院不存在"));
        String next = name.trim();
        if (previous.equals(next)) return;
        try {
            jdbc.update("UPDATE college SET name=? WHERE id=?", next, id);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException("学院名称已存在");
        }
        jdbc.update("UPDATE sys_user SET department=? WHERE college_id=?", next, id);
        // 报名、学院赛负责学院、赛事主办方等保存了学院名称快照的地方也要同步改名
        jdbc.update("UPDATE registration SET college=? WHERE college_id=?", next, id);
        jdbc.update("UPDATE registration SET college=? WHERE college_id IS NULL AND college=?", next, previous);
        jdbc.update("UPDATE event_college_coach SET college=? WHERE college_id=?", next, id);
        jdbc.update("UPDATE event_college_coach SET college=? WHERE college_id IS NULL AND college=?", next, previous);
        jdbc.update("UPDATE event SET organizer=? WHERE organizer=?", next, previous);
    }
}
