package com.sports.modules.match.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MatchPlanningService {
    public record RoundRow(Long eventId, String eventName, Integer eventStatus, Long sportItemId, String sportItemName,
                           int roundNo, String state, int slots, int pairedSlots, int matchCount,
                           boolean canManage, boolean started, boolean registrationClosed, int pending, int approved) {}

    private static final String ROUNDS = """
            SELECT e.id AS event_id,e.event_name,e.status AS event_status,p.id AS item_id,p.item_name,p.responsible_coach_id,
              COALESCE(s.round_no,1) AS round_no, COUNT(s.id) AS slots,
              COUNT(m.schedule_id) AS paired_slots, COALESCE(SUM(m.matches),0) AS match_count,
              MAX(CASE WHEN s.status IN (2,3) THEN 1 ELSE 0 END) AS started,
              e.reg_end_date < CURRENT_DATE AS registration_closed,
              COALESCE(r.pending,0) AS pending, COALESCE(r.approved,0) AS approved,
              CASE WHEN COUNT(s.id)=0 THEN 'NO_SCHEDULE'
                   WHEN SUM(s.matches_published)=COUNT(s.id) THEN 'PUBLISHED'
                   WHEN COUNT(m.schedule_id)<COUNT(s.id) THEN 'NEEDS_MATCHES'
                   ELSE 'READY' END AS state
            FROM sport_item p JOIN event e ON e.id=p.event_id
            LEFT JOIN schedule s ON s.sport_item_id=p.id AND s.event_id=e.id AND s.is_deleted=0 AND s.status<>4
            LEFT JOIN (
                SELECT schedule_id,COUNT(*) AS matches FROM sport_match WHERE is_deleted=0 AND status<>4 GROUP BY schedule_id
            ) m ON m.schedule_id=s.id
            LEFT JOIN (
                SELECT sport_item_id,SUM(status=1) AS pending,SUM(status=2) AS approved
                FROM registration WHERE is_deleted=0 AND status IN (1,2) GROUP BY sport_item_id
            ) r ON r.sport_item_id=p.id
            WHERE p.is_deleted=0 AND e.is_deleted=0 AND e.status IN (2,3,4)
              AND (p.status=1 OR s.id IS NOT NULL) AND
            """ + " " + SportItem.MATCH_REQUIRED_SQL + " " + """
            GROUP BY e.id,e.event_name,e.status,e.reg_end_date,p.id,p.item_name,p.responsible_coach_id,COALESCE(s.round_no,1),r.pending,r.approved
            HAVING e.status<>4 OR COUNT(s.id)>0
            """;

    private final JdbcTemplate jdbc;

    public Page<RoundRow> list(int current, int size, Long eventId, Long sportItemId, Integer roundNo, String state) {
        int page = Math.max(1, current);
        int pageSize = Math.min(50, Math.max(1, size));
        StringBuilder query = new StringBuilder(" FROM (").append(ROUNDS).append(") rounds WHERE 1=1");
        List<Object> arguments = new ArrayList<>();
        addFilter(query, arguments, "event_id", eventId);
        addFilter(query, arguments, "item_id", sportItemId);
        addFilter(query, arguments, "round_no", roundNo);
        addFilter(query, arguments, "state", state);

        Long total = jdbc.queryForObject("SELECT COUNT(*)" + query, Long.class, arguments.toArray());
        arguments.add(pageSize);
        arguments.add((page - 1L) * pageSize);
        List<RoundRow> rows = jdbc.query("SELECT *" + query + " " + """
                ORDER BY FIELD(state, 'NEEDS_MATCHES', 'NO_SCHEDULE', 'READY', 'PUBLISHED'),
                         event_id DESC,item_id,round_no LIMIT ? OFFSET ?
                """, (row, index) -> {
                    int eventStatus = row.getInt("event_status");
                    boolean activeEvent = eventStatus == 2 || eventStatus == 3;
                    return new RoundRow(row.getLong("event_id"), row.getString("event_name"), eventStatus,
                            row.getLong("item_id"), row.getString("item_name"), row.getInt("round_no"), row.getString("state"),
                            row.getInt("slots"), row.getInt("paired_slots"), row.getInt("match_count"),
                            SecurityUtils.isEventOrganizer() && activeEvent, row.getBoolean("started"),
                            row.getBoolean("registration_closed"), row.getInt("pending"), row.getInt("approved"));
                }, arguments.toArray());
        return new Page<RoundRow>(page, pageSize, total == null ? 0 : total).setRecords(rows);
    }

    private void addFilter(StringBuilder query, List<Object> arguments, String column, Object value) {
        if (value != null) {
            query.append(" AND ").append(column).append("=?");
            arguments.add(value);
        }
    }
}
