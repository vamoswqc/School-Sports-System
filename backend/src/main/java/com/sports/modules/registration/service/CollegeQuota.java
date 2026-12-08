package com.sports.modules.registration.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CollegeQuota {
    private final JdbcTemplate jdbc;

    public static String available(String itemAlias, String collegeParameter) {
        return "(" + itemAlias + ".max_per_college <= 0 OR (SELECT COUNT(*) FROM registration quota"
                + " WHERE quota.sport_item_id = " + itemAlias + ".id AND quota.college_id = " + collegeParameter
                + " AND quota.is_deleted = 0 AND quota.status IN (1,2)) < " + itemAlias + ".max_per_college)";
    }

    public long used(Long itemId, Long collegeId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM registration
                WHERE sport_item_id=? AND college_id=? AND is_deleted=0 AND status IN (1,2)
                """, Long.class, itemId, collegeId);
    }

    public Map<Long, Integer> usedByItem(Long eventId, Long collegeId) {
        return jdbc.query("""
                SELECT sport_item_id, COUNT(*) AS used FROM registration
                WHERE event_id=? AND college_id=? AND is_deleted=0 AND status IN (1,2)
                GROUP BY sport_item_id
                """, rows -> {
            Map<Long, Integer> usage = new HashMap<>();
            while (rows.next()) usage.put(rows.getLong("sport_item_id"), rows.getInt("used"));
            return usage;
        }, eventId, collegeId);
    }
}
