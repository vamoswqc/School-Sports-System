package com.sports.modules.schedule.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.mapper.CompetitionResultMapper;
import com.sports.modules.result.service.CompetitionResultService;
import com.sports.modules.schedule.dto.ScheduleParticipantScoreDTO;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.vo.ScheduleParticipantVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 多方/分组赛程参赛名单与本场成绩服务
 */
@Service
@RequiredArgsConstructor
public class ScheduleParticipantService {

    private final ScheduleService scheduleService;
    private final SportItemService sportItemService;
    private final EventAccess eventAccess;
    private final ProjectCoachAccess projectCoaches;
    private final RegistrationMapper registrationMapper;
    private final CompetitionResultMapper resultMapper;
    private final CompetitionResultService resultService;
    private final JdbcTemplate jdbcTemplate;

    public List<ScheduleParticipantVO> listParticipants(Long scheduleId) {
        Schedule schedule = scheduleService.getVisibleSchedule(scheduleId);
        List<ScheduleParticipantVO> rows = jdbcTemplate.query("""
                SELECT sp.id, sp.schedule_id, sp.user_id, sp.registration_id,
                       COALESCE(NULLIF(r.team_name,''), NULLIF(u.real_name,''), u.username) AS display_name,
                       u.student_no, r.team_name, COALESCE(c.name, r.college, u.department) AS college,
                       sp.lane_no, sp.score, sp.score_text, sp.ranking, sp.result_status, sp.remark
                FROM schedule_participant sp
                JOIN sys_user u ON u.id = sp.user_id AND u.is_deleted = 0
                LEFT JOIN registration r ON r.id = sp.registration_id AND r.is_deleted = 0
                LEFT JOIN college c ON c.id = COALESCE(r.college_id, u.college_id)
                WHERE sp.schedule_id = ?
                ORDER BY sp.lane_no, sp.id
                """, (rs, idx) -> new ScheduleParticipantVO(
                rs.getLong("id"),
                rs.getLong("schedule_id"),
                rs.getLong("user_id"),
                rs.getObject("registration_id", Long.class),
                rs.getString("display_name"),
                rs.getString("student_no"),
                rs.getString("team_name"),
                rs.getString("college"),
                rs.getInt("lane_no"),
                rs.getBigDecimal("score"),
                rs.getString("score_text"),
                rs.getObject("ranking", Integer.class),
                rs.getString("result_status"),
                rs.getString("remark")
        ), scheduleId);
        if (!rows.isEmpty()) {
            return rows;
        }
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || item.needsMatch()) {
            return List.of();
        }
        List<ScheduleParticipantVO> fallback = jdbcTemplate.query("""
                SELECT r.id AS registration_id, r.user_id,
                       COALESCE(NULLIF(r.team_name,''), NULLIF(u.real_name,''), u.username) AS display_name,
                       u.student_no, r.team_name, COALESCE(c.name, r.college, u.department) AS college
                FROM registration r
                JOIN sys_user u ON u.id = r.user_id AND u.is_deleted = 0
                LEFT JOIN college c ON c.id = COALESCE(r.college_id, u.college_id)
                WHERE r.sport_item_id = ? AND r.status = 2 AND r.is_deleted = 0
                ORDER BY r.id
                """, (rs, idx) -> new ScheduleParticipantVO(
                null,
                scheduleId,
                rs.getLong("user_id"),
                rs.getLong("registration_id"),
                rs.getString("display_name"),
                rs.getString("student_no"),
                rs.getString("team_name"),
                rs.getString("college"),
                idx + 1,
                null,
                null,
                null,
                "NORMAL",
                null
        ), schedule.getSportItemId());
        return fallback;
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveBatchScores(Long scheduleId, List<ScheduleParticipantScoreDTO> inputs) {
        if (!SecurityUtils.isTeacher()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "本场成绩仅限体育项目负责人录入");
        }
        if (inputs == null || inputs.isEmpty()) {
            throw new BusinessException("请至少提交一条参赛成绩");
        }
        Schedule schedule = scheduleService.getById(scheduleId);
        if (schedule == null || Integer.valueOf(4).equals(schedule.getStatus())) {
            throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
        }
        Event event = eventAccess.lock(schedule.getEventId());
        if (event.getStatus() != EventAccess.ONGOING && event.getStatus() != EventAccess.ENDED) {
            throw new BusinessException("赛事开始后才能录入本场成绩");
        }
        if (!Boolean.TRUE.equals(schedule.getPublished())) {
            throw new BusinessException("请先由赛事组织者发布该赛程后再录入本场成绩");
        }
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || !Objects.equals(item.getEventId(), event.getId())) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        projectCoaches.requireAssigned(item.getId());

        List<Registration> regs = registrationMapper.selectList(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, event.getId())
                .eq(Registration::getSportItemId, item.getId())
                .eq(Registration::getStatus, 2));
        Map<Long, Registration> regByUser = new HashMap<>();
        for (Registration r : regs) {
            regByUser.put(r.getUserId(), r);
        }

        List<Map<String, Object>> existingRows = jdbcTemplate.queryForList(
                "SELECT id, user_id, lane_no FROM schedule_participant WHERE schedule_id=?", scheduleId);
        Map<Long, Integer> laneByUser = new HashMap<>();
        int maxLane = 0;
        for (Map<String, Object> row : existingRows) {
            Long uid = ((Number) row.get("user_id")).longValue();
            int lane = ((Number) row.get("lane_no")).intValue();
            laneByUser.put(uid, lane);
            maxLane = Math.max(maxLane, lane);
        }

        List<ScheduleParticipantScoreDTO> normalized = new ArrayList<>();
        for (ScheduleParticipantScoreDTO input : inputs) {
            if (!regByUser.containsKey(input.getUserId())) {
                throw new BusinessException("存在未通过该项目报名审核的参赛者");
            }
            String st = StringUtils.hasText(input.getResultStatus()) ? input.getResultStatus().trim().toUpperCase() : "NORMAL";
            if (!List.of("NORMAL", "DNS", "DNF", "DSQ").contains(st)) {
                throw new BusinessException("请选择有效的成绩状态");
            }
            input.setResultStatus(st);
            if ("NORMAL".equals(st)) {
                BigDecimal score = input.getScore();
                if (score == null || score.signum() < 0
                        || score.compareTo(new BigDecimal("99999999.99")) > 0
                        || score.stripTrailingZeros().scale() > 2) {
                    throw new BusinessException("正常完赛选手请填写有效成绩（最多两位小数）");
                }
            } else {
                input.setScore(null);
            }
            normalized.add(input);
        }

        // Compute in-heat ranking for NORMAL scores
        boolean asc = "TIME".equalsIgnoreCase(item.getScoreType()) || "ASC".equalsIgnoreCase(item.getSortRule());
        List<ScheduleParticipantScoreDTO> normalList = new ArrayList<>(normalized.stream()
                .filter(d -> "NORMAL".equals(d.getResultStatus()))
                .toList());
        normalList.sort(asc
                ? Comparator.comparing(ScheduleParticipantScoreDTO::getScore)
                : Comparator.comparing(ScheduleParticipantScoreDTO::getScore).reversed());
        Map<Long, Integer> heatRank = new HashMap<>();
        BigDecimal prevScore = null;
        int currentRank = 0;
        for (int i = 0; i < normalList.size(); i++) {
            ScheduleParticipantScoreDTO row = normalList.get(i);
            if (prevScore == null || row.getScore().compareTo(prevScore) != 0) {
                currentRank = i + 1;
            }
            heatRank.put(row.getUserId(), currentRank);
            prevScore = row.getScore();
        }

        for (ScheduleParticipantScoreDTO dto : normalized) {
            Registration reg = regByUser.get(dto.getUserId());
            Integer laneNo = laneByUser.get(dto.getUserId());
            if (laneNo == null) {
                laneNo = ++maxLane;
                laneByUser.put(dto.getUserId(), laneNo);
            }
            Integer rank = heatRank.get(dto.getUserId());
            int updated = jdbcTemplate.update("""
                    UPDATE schedule_participant
                    SET registration_id=?, score=?, score_text=?, ranking=?, result_status=?, remark=?
                    WHERE schedule_id=? AND user_id=?
                    """, reg.getId(), dto.getScore(), dto.getScoreText(), rank, dto.getResultStatus(), dto.getRemark(),
                    scheduleId, dto.getUserId());
            if (updated == 0) {
                jdbcTemplate.update("""
                        INSERT INTO schedule_participant (schedule_id, event_id, sport_item_id, registration_id, user_id, lane_no, score, score_text, ranking, result_status, remark)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, scheduleId, event.getId(), item.getId(), reg.getId(), dto.getUserId(), laneNo,
                        dto.getScore(), dto.getScoreText(), rank, dto.getResultStatus(), dto.getRemark());
            }

            // Upsert into overall project result and mark unpublished for organizer review
            CompetitionResult existingResult = resultMapper.selectOne(new LambdaQueryWrapper<CompetitionResult>()
                    .eq(CompetitionResult::getEventId, event.getId())
                    .eq(CompetitionResult::getSportItemId, item.getId())
                    .eq(CompetitionResult::getUserId, dto.getUserId()));
            if (existingResult == null) {
                CompetitionResult created = new CompetitionResult();
                created.setEventId(event.getId());
                created.setSportItemId(item.getId());
                created.setScheduleId(scheduleId);
                created.setRegistrationId(reg.getId());
                created.setUserId(dto.getUserId());
                created.setScore(dto.getScore());
                created.setScoreText(dto.getScoreText());
                created.setScoreUnit(item.getScoreUnit());
                created.setResultType(item.getScoreType());
                created.setResultStatus(dto.getResultStatus());
                created.setRemark(dto.getRemark());
                created.setRecorderId(SecurityUtils.getUserId());
                created.setPublished(false);
                created.setPoints(0);
                resultMapper.insert(created);
            } else {
                existingResult.setScheduleId(scheduleId);
                existingResult.setRegistrationId(reg.getId());
                existingResult.setScore(dto.getScore());
                existingResult.setScoreText(dto.getScoreText());
                if (!StringUtils.hasText(existingResult.getScoreUnit())) {
                    existingResult.setScoreUnit(item.getScoreUnit());
                }
                existingResult.setResultType(item.getScoreType());
                existingResult.setResultStatus(dto.getResultStatus());
                existingResult.setRemark(dto.getRemark());
                existingResult.setPublished(false);
                resultMapper.updateById(existingResult);
            }
        }
        resultService.recalculateRanking(event.getId(), item.getId());
        jdbcTemplate.update("UPDATE schedule SET status=3 WHERE id=? AND status IN (1,2) AND is_deleted=0", scheduleId);
    }

    public void insertParticipants(Long scheduleId, Long eventId, Long sportItemId,
                                   Map<Long, Long> regIdByCaptain, List<Long> captainIds) {
        if (captainIds == null || captainIds.isEmpty()) return;
        for (int i = 0; i < captainIds.size(); i++) {
            Long uid = captainIds.get(i);
            jdbcTemplate.update("""
                    INSERT INTO schedule_participant (schedule_id, event_id, sport_item_id, registration_id, user_id, lane_no, result_status)
                    VALUES (?, ?, ?, ?, ?, ?, 'NORMAL')
                    ON DUPLICATE KEY UPDATE lane_no = VALUES(lane_no), registration_id = VALUES(registration_id)
                    """, scheduleId, eventId, sportItemId, regIdByCaptain.get(uid), uid, i + 1);
        }
    }

    public void deleteByScheduleIds(List<Long> scheduleIds) {
        if (scheduleIds == null || scheduleIds.isEmpty()) return;
        String placeholders = String.join(",", Collections.nCopies(scheduleIds.size(), "?"));
        jdbcTemplate.update("DELETE FROM schedule_participant WHERE schedule_id IN (" + placeholders + ")",
                scheduleIds.toArray());
    }
}
