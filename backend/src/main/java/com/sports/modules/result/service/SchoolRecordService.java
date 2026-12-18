package com.sports.modules.result.service;

import com.sports.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.mapper.CompetitionResultMapper;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SchoolRecordService {
    private static final Set<String> REVIEWABLE = Set.of("PENDING", "NEEDS_REVIEW");
    private static final String ELIGIBLE = """
            r.is_deleted = 0 AND r.published = 1 AND e.status = 4
            AND r.result_status = 'NORMAL' AND r.score > 0 AND i.is_deleted = 0
            """;
    private static final String RECORD_ROWS = """
            SELECT sc.result_id, sc.record_kind, sc.achieved_on, sc.status, sc.is_demo,
                   e.id AS event_id, e.event_name, i.id AS sport_item_id, i.item_name, i.gender_limit,
                   COALESCE(NULLIF(TRIM(reg.team_name), ''),
                     CONCAT(LEFT(NULLIF(TRIM(u.real_name), ''), 1), '**'), '选手') AS holder,
                   r.score, r.score_unit, (
            """ + ELIGIBLE + """
            ) AS eligible
            FROM school_record sc
            JOIN result r ON r.id = sc.result_id
            JOIN event e ON e.id = r.event_id AND e.is_deleted = 0
            JOIN sport_item i ON i.id = r.sport_item_id AND i.event_id = e.id
            LEFT JOIN registration reg ON reg.id = r.registration_id AND reg.is_deleted = 0
                AND reg.event_id = r.event_id AND reg.sport_item_id = r.sport_item_id AND reg.user_id = r.user_id
            LEFT JOIN sys_user u ON u.id = r.user_id AND u.is_deleted = 0
            """;
    private static final RowMapper<RecordRow> ROW_MAPPER = (rs, rowNum) -> new RecordRow(
            rs.getLong("result_id"), rs.getString("record_kind"), rs.getObject("achieved_on", LocalDate.class),
            rs.getString("status"), rs.getBoolean("is_demo"), rs.getLong("event_id"), rs.getString("event_name"),
            rs.getLong("sport_item_id"), rs.getString("item_name"), rs.getInt("gender_limit"),
            rs.getString("holder"), rs.getBigDecimal("score"), rs.getString("score_unit"), rs.getBoolean("eligible"));

    private final JdbcTemplate jdbc;
    private final EventAccess eventAccess;
    private final CompetitionResultMapper resultMapper;
    private final SportItemService sportItems;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    public record RecordRow(long resultId, String recordKind, LocalDate achievedOn, String status, boolean demo,
                            long eventId, String eventName, long sportItemId, String itemName, int genderLimit,
                            String holder, BigDecimal score, String unit, boolean eligible) {}

    private record RecordGroup(String kind, int genderLimit, boolean demo) {}


    private record AutoCandidate(long resultId, String kind, int genderLimit, boolean demo,
                                 BigDecimal score, LocalDate achievedOn, Long submittedBy) {}

    private boolean betterScore(String kind, BigDecimal a, BigDecimal b) {
        if (a == null) return false;
        if (b == null) return true;
        boolean high = "LONG_JUMP".equals(kind) || "SHOT_PUT".equals(kind);
        return high ? a.compareTo(b) > 0 : a.compareTo(b) < 0;
    }

    /**
     * 校纪录不再依赖人工提报：已结束赛事中已发布的有效成绩自动与现有校纪录比较，
     * 更优的最佳成绩直接生成已核定校纪录。
     */
    @Transactional
    public int autoEvaluateEndedEvents() {
        List<RecordRow> approved = jdbc.query(RECORD_ROWS + " WHERE sc.status = 'APPROVED' AND " + ELIGIBLE, ROW_MAPPER);
        Map<RecordGroup, BigDecimal> approvedBest = new HashMap<>();
        for (RecordRow row : approved) {
            RecordGroup group = new RecordGroup(row.recordKind(), row.genderLimit(), row.demo());
            BigDecimal current = approvedBest.get(group);
            if (current == null || betterScore(row.recordKind(), row.score(), current)) approvedBest.put(group, row.score());
        }
        List<Event> events = jdbc.query("SELECT id, event_name AS name, status, start_date, end_date FROM event WHERE is_deleted=0 AND status=4", (rs, n) -> {
            Event e = new Event();
            e.setId(rs.getLong("id"));
            e.setName(rs.getString("name"));
            e.setStatus(rs.getInt("status"));
            e.setStartDate(rs.getObject("start_date", LocalDate.class));
            e.setEndDate(rs.getObject("end_date", LocalDate.class));
            return e;
        });
        Map<RecordGroup, AutoCandidate> bestCandidate = new HashMap<>();
        for (Event event : events) {
            if (event.getEndDate() == null) continue;
            List<Long> resultIds = jdbc.queryForList(
                    "SELECT id FROM result WHERE event_id=? AND is_deleted=0 AND published=1 AND result_status='NORMAL' AND score>0",
                    Long.class, event.getId());
            for (Long resultId : resultIds) {
                CompetitionResult result = resultMapper.selectById(resultId);
                if (result == null) continue;
                SportItem item = sportItems.getById(result.getSportItemId());
                if (item == null) continue;
                String kind;
                try {
                    kind = eligibleKind(event, result, event.getEndDate());
                } catch (BusinessException ignored) {
                    continue;
                }
                int gender = item.getGenderLimit() == null ? 0 : item.getGenderLimit();
                boolean demo = event.getName().startsWith("【模拟】");
                RecordGroup group = new RecordGroup(kind, gender, demo);
                AutoCandidate candidate = new AutoCandidate(resultId, kind, gender, demo, result.getScore(),
                        event.getEndDate(), result.getRecorderId());
                AutoCandidate current = bestCandidate.get(group);
                if (current == null || betterScore(kind, candidate.score(), current.score())) bestCandidate.put(group, candidate);
            }
        }
        int inserted = 0;
        for (Map.Entry<RecordGroup, AutoCandidate> entry : bestCandidate.entrySet()) {
            RecordGroup group = entry.getKey();
            AutoCandidate candidate = entry.getValue();
            BigDecimal current = approvedBest.get(group);
            if (current != null && !betterScore(group.kind(), candidate.score(), current)) continue;
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM school_record WHERE result_id=?", Integer.class, candidate.resultId());
            if (exists != null && exists > 0) continue;
            long submittedBy = candidate.submittedBy() == null ? 1L : candidate.submittedBy();
            jdbc.update("""
                    INSERT INTO school_record (result_id, record_kind, achieved_on, is_demo, status, submitted_by)
                    VALUES (?, ?, ?, ?, 'APPROVED', ?)
                    """, candidate.resultId(), candidate.kind(), candidate.achievedOn(), candidate.demo() ? 1 : 0, submittedBy);
            inserted++;
        }
        return inserted;
    }

    public List<RecordRow> publishedRecords() {
        autoEvaluateEndedEvents();
        List<RecordRow> rows = jdbc.query(RECORD_ROWS + " WHERE sc.status = 'APPROVED' AND " + ELIGIBLE + """
                ORDER BY sc.is_demo, sc.record_kind, i.gender_limit,
                    CASE WHEN sc.record_kind IN ('LONG_JUMP', 'SHOT_PUT') THEN -r.score ELSE r.score END,
                    sc.achieved_on, sc.result_id
                """, ROW_MAPPER);
        Map<RecordGroup, BigDecimal> best = new HashMap<>();
        return rows.stream().filter(row -> best.computeIfAbsent(
                new RecordGroup(row.recordKind(), row.genderLimit(), row.demo()), key -> row.score())
                .compareTo(row.score()) == 0).toList();
    }

    public List<RecordRow> managementRecords() {
        autoEvaluateEndedEvents();
        String order = """
                ORDER BY CASE sc.status WHEN 'NEEDS_REVIEW' THEN 0 WHEN 'PENDING' THEN 1 ELSE 2 END,
                    sc.update_time DESC, sc.result_id DESC
                """;
        return jdbc.query(RECORD_ROWS + order, ROW_MAPPER);
    }

    @Transactional
    public void submit(Long resultId, LocalDate achievedOn) {
        Event event = lockSourceEvent(resultId);
        CompetitionResult result = lockSourceResult(resultId);
        String kind = eligibleKind(event, result, achievedOn);
        List<String> states = jdbc.queryForList("SELECT status FROM school_record WHERE result_id = ? FOR UPDATE",
                String.class, resultId);
        if (states.isEmpty()) {
            jdbc.update("""
                    INSERT INTO school_record (result_id, record_kind, achieved_on, is_demo, submitted_by)
                    VALUES (?, ?, ?, ?, ?)
                    """, resultId, kind, achievedOn, event.getName().startsWith("【模拟】"), SecurityUtils.getUserId());
        } else if ("REJECTED".equals(states.get(0))) {
            jdbc.update("""
                    UPDATE school_record SET status = 'PENDING', achieved_on = ?, submitted_by = ?,
                        reviewed_by = NULL, reviewed_at = NULL
                    WHERE result_id = ?
                    """, achievedOn, SecurityUtils.getUserId(), resultId);
        } else {
            throw new BusinessException("该成绩已有校纪录提报，请在校纪录管理中查看");
        }
    }

    @Transactional
    public void review(Long resultId, boolean approved) {
        Event event = lockSourceEvent(resultId);
        RecordRow row = jdbc.query(RECORD_ROWS + " WHERE sc.result_id = ? FOR UPDATE", ROW_MAPPER, resultId)
                .stream().findFirst().orElseThrow(() -> new BusinessException(ResultCode.NOT_FOUND));
        if (!REVIEWABLE.contains(row.status())) {
            throw new BusinessException("该纪录已处理，请刷新列表");
        }
        if (approved) {
            String kind = eligibleKind(event, lockSourceResult(resultId), row.achievedOn());
            if (!kind.equals(row.recordKind())) {
                throw new BusinessException("来源项目规格已有变化，请退回后重新提报");
            }
        }
        jdbc.update("""
                UPDATE school_record SET status = ?, reviewed_by = ?, reviewed_at = NOW()
                WHERE result_id = ?
                """, approved ? "APPROVED" : "REJECTED", SecurityUtils.getUserId(), resultId);
    }

    private Event lockSourceEvent(Long resultId) {
        List<Long> ids = jdbc.queryForList("SELECT event_id FROM result WHERE id = ?", Long.class, resultId);
        if (ids.isEmpty()) throw new BusinessException(ResultCode.NOT_FOUND);
        Event event = eventAccess.lock(ids.get(0));
        eventAccess.requireVisible(event);
        CompetitionResult source = resultMapper.selectById(resultId);
        if (source == null) throw new BusinessException(ResultCode.NOT_FOUND);
        projectCoaches.requireAssigned(source.getSportItemId());
        return event;
    }

    private CompetitionResult lockSourceResult(Long id) {
        return resultMapper.selectOne(new LambdaQueryWrapper<CompetitionResult>()
                .eq(CompetitionResult::getId, id).last("FOR UPDATE"));
    }

    private String eligibleKind(Event event, CompetitionResult result, LocalDate date) {
        if (result == null || event.getStatus() != EventAccess.ENDED || !Boolean.TRUE.equals(result.getPublished())
                || !"NORMAL".equals(result.getResultStatus()) || result.getScore() == null || result.getScore().signum() <= 0) {
            throw new BusinessException("校纪录须来自已结束赛事中已发布的有效成绩");
        }
        if (date.isBefore(event.getStartDate()) || date.isAfter(event.getEndDate()) || date.isAfter(LocalDate.now())) {
            throw new BusinessException("创纪录日期须在来源赛事的举办日期内");
        }
        SportItem item = sportItems.getById(result.getSportItemId());
        if (item == null || !event.getId().equals(item.getEventId())) {
            throw new BusinessException("来源项目不存在");
        }
        String name = item.getName().replaceAll("[\\s　]", "").replace('×', 'x').toLowerCase()
                .replaceFirst("^(男子|女子|混合)", "");
        String kind = switch (name) {
            case "100米" -> "RUN_100";
            case "跳远" -> "LONG_JUMP";
            case "铅球" -> "SHOT_PUT";
            case "4x100米接力" -> "RELAY_4X100";
            case "50米自由泳" -> "SWIM_50";
            default -> throw new BusinessException("该项目暂未纳入校纪录目录");
        };
        boolean distance = "LONG_JUMP".equals(kind) || "SHOT_PUT".equals(kind);
        boolean relay = "RELAY_4X100".equals(kind);
        if (!(distance ? "DISTANCE" : "TIME").equals(item.getScoreType())
                || !(distance ? "米" : "秒").equals(result.getScoreUnit())
                || relay != "TEAM".equals(item.getParticipationMode())
                || (relay && (!Integer.valueOf(4).equals(item.getMinTeamSize()) || !Integer.valueOf(4).equals(item.getMaxTeamSize())))) {
            throw new BusinessException("来源成绩的计量单位或参赛规格与校纪录项目不一致");
        }
        return kind;
    }
}
